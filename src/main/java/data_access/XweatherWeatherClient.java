package data_access;

import entity.WeatherReport;
import entity.WeatherReport.ConditionCode;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import use_case.weather.WeatherDataAccessInterface;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class XweatherWeatherClient implements WeatherDataAccessInterface {
    private static final String BASE_URL = "https://data.api.xweather.com/forecasts/";
    private static final Set<String> COUNTRIES_WITH_REGIONS = Set.of(
            "ca", "canada", "us", "usa", "united states", "united states of america", "cn", "china");
    private final String baseUrl;
    private final Clock clock;
    private final String clientId;
    private final String clientSecret;
    private final HttpClient httpClient;

    public XweatherWeatherClient(String clientId, String clientSecret) {
        this(clientId, clientSecret, BASE_URL,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build(),
                Clock.systemUTC());
    }

    XweatherWeatherClient(String clientId, String clientSecret,
                          String baseUrl, HttpClient httpClient, Clock clock) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
        this.httpClient = httpClient;
        this.clock = clock;
    }

    public static XweatherWeatherClient fromEnvironment() {
        String clientId = System.getenv("XWEATHER_CLIENT_ID");
        String clientSecret = System.getenv("XWEATHER_CLIENT_SECRET");
        if (clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank()) {
            return new XweatherWeatherClient(clientId, clientSecret);
        }

        String key = DotEnv.read(Path.of(".env")).getOrDefault("xweatherapi", "");
        int separator = key.indexOf('_');
        if (separator <= 0 || separator == key.length() - 1) {
            return new XweatherWeatherClient(clientId, clientSecret);
        }
        return new XweatherWeatherClient(key.substring(0, separator), key.substring(separator + 1));
    }

    @Override
    public List<WeatherReport> getForecast(String city, String province, String country) {
        if (clientId.isBlank() || clientSecret.isBlank()) {
            throw new IllegalStateException("Weather service credentials are not configured.");
        }

        boolean includeRegion = !province.isBlank()
                && COUNTRIES_WITH_REGIONS.contains(country.toLowerCase(Locale.ROOT));
        String location = city + (includeRegion ? "," + province : "") + "," + country;
        String url = baseUrl + encode(location)
                + "?filter=day&limit=7"
                + "&client_id=" + encode(clientId)
                + "&client_secret=" + encode(clientSecret);

        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json").GET().build();

        try {
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int status = response.statusCode();
            if (status == 401 || status == 403) {
                throw new IllegalStateException("Weather service access was denied.");
            }
            if (status == 429) {
                throw new IllegalStateException("Request limit reached. Please try again later.");
            }
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("Could not load the forecast. HTTP " + status + ".");
            }
            return parseForecast(response.body());
        } catch (IOException exception) {
            throw new IllegalStateException("Could not connect. Check your internet and try again.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("The weather request was interrupted.");
        }
    }

    private List<WeatherReport> parseForecast(String body) {
        try {
            JSONObject root = new JSONObject(body);
            if (!root.getBoolean("success")) {
                throw new IllegalStateException(
                        "Forecast unavailable. Check the location and weather service access.");
            }

            JSONArray results = root.getJSONArray("response");
            if (results.length() == 0) {
                throw new IllegalStateException("No forecast was found for this location.");
            }

            JSONObject result = results.getJSONObject(0);
            JSONObject place = result.getJSONObject("place");
            List<String> parts = new ArrayList<>();
            parts.add(place.getString("name"));
            String state = place.optString("state", "");
            if (!state.isBlank()) {
                parts.add(state.toUpperCase(Locale.ROOT));
            }
            parts.add(place.getString("country").toUpperCase(Locale.ROOT));
            String location = String.join(", ", parts);

            ZoneId zone = ZoneId.of(result.getJSONObject("profile").getString("tz"));
            LocalDate today = LocalDate.now(clock.withZone(zone));
            JSONArray periods = result.getJSONArray("periods");
            Map<LocalDate, WeatherReport> days = new TreeMap<>();

            for (int index = 0; index < periods.length(); index++) {
                JSONObject period = periods.getJSONObject(index);
                LocalDate date = OffsetDateTime.parse(
                        period.getString("dateTimeISO")).toLocalDate();
                if (date.isBefore(today) || !date.isBefore(today.plusDays(7))) {
                    continue;
                }

                double temperature = period.getDouble("avgTempC");
                String condition = period.getString("weather");
                if (!Double.isFinite(temperature) || condition.isBlank()) {
                    throw new IllegalStateException("The forecast contains incomplete weather data.");
                }
                ConditionCode code = conditionCode(period.optString("weatherPrimaryCoded", ""));
                days.putIfAbsent(date, new WeatherReport(location, date, temperature, condition, code, zone));
            }

            if (days.isEmpty()) {
                throw new IllegalStateException("No forecast is available for the next seven days.");
            }
            return new ArrayList<>(days.values());
        } catch (JSONException | DateTimeException exception) {
            throw new IllegalStateException("The weather service returned incomplete or invalid data.");
        }
    }

    private static ConditionCode conditionCode(String codedWeather) {
        String[] parts = codedWeather.split(":", -1);
        if (parts.length != 3) {
            return ConditionCode.UNKNOWN;
        }
        switch (parts[2]) {
            case "CL": case "FW":
                return ConditionCode.CLEAR;
            case "SC": case "BK": case "OV":
                return ConditionCode.CLOUDY;
            case "R": case "RW": case "L": case "ZR": case "ZL":
                return ConditionCode.RAIN;
            case "S": case "SW": case "BS": case "RS": case "SI": case "WM": case "IP":
                return ConditionCode.SNOW;
            case "T": case "TO": case "FC": case "WP":
                return ConditionCode.STORM;
            default:
                return ConditionCode.UNKNOWN;
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}

package interface_adapter.weather;

import entity.WeatherReport.ConditionCode;
import use_case.weather.GetWeatherOutputData;

import java.time.Instant;
import java.time.LocalDate;

/** The first available forecast day, in the resolved location's time zone. */
public final class WeatherSummary {
    public enum ValueKind { DAILY_AVERAGE_FORECAST, CURRENT_OBSERVATION }

    public final String location;
    public final double temperatureC;
    public final ConditionCode conditionCode;
    public final String conditionText;
    public final LocalDate forecastDate;
    public final Instant fetchedAt;
    public final ValueKind valueKind;
    public final java.time.ZoneId locationZone;

    public boolean isToday() { return forecastDate.equals(LocalDate.now(locationZone)); }

    WeatherSummary(GetWeatherOutputData forecast) {
        GetWeatherOutputData.Day day = forecast.getDays().get(0);
        location = forecast.getLocation();
        locationZone = forecast.getLocationZone();
        temperatureC = day.getTemperature();
        conditionCode = day.getConditionCode();
        conditionText = day.getCondition();
        forecastDate = day.getDate();
        fetchedAt = forecast.getFetchedAt();
        valueKind = ValueKind.DAILY_AVERAGE_FORECAST;
    }
}

package view;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** Read-only, bundled display choices. No profile persistence or network calls. */
final class LocationCatalog {
    static final class Country {
        final String name;
        final String code;
        final List<Region> regions;
        Country(String name, String code, List<Region> regions) {
            this.name = name;
            this.code = code;
            this.regions = List.copyOf(regions);
        }
        @Override public String toString() { return name; }
    }
    static final class Region {
        final String name;
        final String code;
        final List<String> cities;
        Region(String name, String code, List<String> cities) {
            this.name = name;
            this.code = code;
            this.cities = List.copyOf(cities);
        }
        @Override public String toString() { return name; }
    }
    private static LocationCatalog cached;
    final List<Country> countries;
    private LocationCatalog(List<Country> countries) { this.countries = List.copyOf(countries); }
    static synchronized LocationCatalog load() {
        if (cached != null) {
            return cached;
        }
        try (InputStream resource =
                LocationCatalog.class.getResourceAsStream("/view/locations/catalog.json.gz")) {
            if (resource == null) {
                throw new IllegalStateException("Location catalog is missing.");
            }
            try (GZIPInputStream gzip = new GZIPInputStream(resource)) {
                JSONArray array = new JSONArray(new String(gzip.readAllBytes(), StandardCharsets.UTF_8));
                List<Country> countries = new ArrayList<>();
                for (int i = 0; i < array.length(); i++) {
                    JSONObject country = array.getJSONObject(i);
                    JSONArray regions = country.getJSONArray("regions");
                    List<Region> regionItems = new ArrayList<>();
                    for (int j = 0; j < regions.length(); j++) {
                        JSONObject region = regions.getJSONObject(j);
                        JSONArray cities = region.getJSONArray("cities");
                        List<String> cityNames = new ArrayList<>();
                        for (int k = 0; k < cities.length(); k++) {
                            cityNames.add(cities.getString(k));
                        }
                        regionItems.add(
                                new Region(
                                        region.getString("name"),
                                        region.getString("code"),
                                        cityNames));
                    }
                    countries.add(
                            new Country(
                                    country.getString("name"),
                                    country.getString("code"),
                                    regionItems));
                }
                cached = new LocationCatalog(countries);
                return cached;
            }
        } catch (Exception error) {
            throw new IllegalStateException("Could not load the offline location list.", error);
        }
    }
}

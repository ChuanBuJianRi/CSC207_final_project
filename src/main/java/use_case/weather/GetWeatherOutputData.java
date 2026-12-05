package use_case.weather;

import entity.WeatherReport.ConditionCode;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public class GetWeatherOutputData {
    private final String location;
    private final List<Day> days;
    private final Instant fetchedAt;
    private final java.time.ZoneId locationZone;

    public GetWeatherOutputData(String location, List<Day> days) {
        this(location, days, java.time.ZoneId.systemDefault());
    }

    public GetWeatherOutputData(String location, List<Day> days, java.time.ZoneId locationZone) {
        this.locationZone = locationZone;
        this.fetchedAt = Instant.now();
        this.location = location;
        this.days = List.copyOf(days);
    }

    public java.time.ZoneId getLocationZone() { return locationZone; }

    public String getLocation() {
        return location;
    }

    public Instant getFetchedAt() {
        return fetchedAt;
    }

    public List<Day> getDays() {
        return days;
    }

    public static final class Day {
        private final LocalDate date;
        private final double temperature;
        private final String condition;
        private final ConditionCode conditionCode;

        public Day(LocalDate date, double temperature, String condition) {
            this(date, temperature, condition, ConditionCode.UNKNOWN);
        }

        public Day(LocalDate date, double temperature, String condition, ConditionCode conditionCode) {
            this.conditionCode = conditionCode;
            this.date = date;
            this.temperature = temperature;
            this.condition = condition;
        }

        public LocalDate getDate() {
            return date;
        }

        public double getTemperature() {
            return temperature;
        }

        public ConditionCode getConditionCode() {
            return conditionCode;
        }

        public String getCondition() {
            return condition;
        }
    }
}

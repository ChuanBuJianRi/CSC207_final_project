package entity;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Weather information for a city on a specific date.
 */
public class WeatherReport {
    public enum ConditionCode { CLEAR, CLOUDY, RAIN, SNOW, STORM, UNKNOWN }

    private final String city;
    private final LocalDate date;
    private final double temperature;
    private final String condition;
    private final ConditionCode conditionCode;
    private final ZoneId locationZone;

    public static String formatLabel(String name, int score) {
        return name + score;
    }
    public WeatherReport(String city, LocalDate date,
                         double temperature, String condition) {
        this(city, date, temperature, condition, ConditionCode.UNKNOWN);
    }

    public WeatherReport(String city, LocalDate date, double temperature,
                         String condition, ConditionCode conditionCode) {
        this(city, date, temperature, condition, conditionCode, ZoneId.systemDefault());
    }

    public WeatherReport(String city, LocalDate date, double temperature,
                         String condition, ConditionCode conditionCode, ZoneId locationZone) {
        this.locationZone = java.util.Objects.requireNonNull(locationZone);
        this.conditionCode = conditionCode;
        this.city = city;
        this.date = date;
        this.temperature = temperature;
        this.condition = condition;
    }

    public ZoneId getLocationZone() { return locationZone; }

    public String getCity() {
        return city;
    }

    public LocalDate getDate() {
        return date;
    }

    /**
     * Returns the temperature in degrees Celsius.
     */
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

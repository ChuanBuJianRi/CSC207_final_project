package view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import entity.WeatherReport.ConditionCode;

import interface_adapter.weather.WeatherPresenter;
import interface_adapter.weather.WeatherViewModel;

import org.junit.jupiter.api.Test;

import use_case.weather.GetWeatherOutputData;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.swing.SwingUtilities;

class WeatherBadgeTest {
    @Test void everyConditionUsesItsOwnBundledGifAndMissingDataNeverLooksSunny() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            WeatherBadge badge = new WeatherBadge(() -> { });
            assertEquals(ConditionCode.UNKNOWN, badge.condition());
            for (ConditionCode code : ConditionCode.values()) {
                badge.showForecast(summary(LocalDate.now(), code, ZoneId.systemDefault()).getSummary());
                assertEquals(code, badge.condition());
                assertNotNull(badge.getIcon());
            }
            badge.showForecast(summary(LocalDate.now(), ConditionCode.CLEAR, ZoneId.systemDefault()).getSummary());
            javax.swing.Icon firstFrame = badge.getIcon();
            java.awt.image.BufferedImage image = (java.awt.image.BufferedImage)
                    ((javax.swing.ImageIcon) firstFrame).getImage();
            assertNotEquals(new java.awt.Color(237, 243, 253).getRGB(), image.getRGB(80, 48),
                    "The first frame must contain the weather artwork, not just its background");
            badge.advanceFrame();
            assertNotSame(firstFrame, badge.getIcon());
            badge.showStatus("Weather unavailable", "Offline");
            assertEquals(ConditionCode.UNKNOWN, badge.condition());
            assertNull(badge.summary());
        });
        for (ConditionCode code : List.of(ConditionCode.CLEAR, ConditionCode.CLOUDY,
                ConditionCode.RAIN, ConditionCode.SNOW, ConditionCode.STORM)) {
            String path = "/view/weather/" + code.name().toLowerCase(Locale.ROOT) + ".gif";
            try (ImageInputStream input = ImageIO.createImageInputStream(getClass().getResourceAsStream(path))) {
                ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
                try {
                    reader.setInput(input);
                    assertTrue(reader.getNumImages(true) > 1, "Expected animated GIF: " + path);
                    assertEquals(160, reader.getWidth(0));
                    assertEquals(108, reader.getHeight(0));
                } finally { reader.dispose(); }
            }
        }
    }

    @Test void todayUsesTheForecastLocationsTimeZoneAndRejectsOtherDays() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ZoneId zone = ZoneId.of("Pacific/Kiritimati");
            LocalDate today = LocalDate.now(zone);
            WeatherBadge badge = new WeatherBadge(() -> { });
            badge.showForecast(summary(today, ConditionCode.RAIN, zone).getSummary());
            assertEquals(ConditionCode.RAIN, badge.condition());
            badge.showForecast(summary(today.plusDays(1), ConditionCode.CLEAR, zone).getSummary());
            assertEquals(ConditionCode.UNKNOWN, badge.condition());
            assertEquals("No forecast today", badge.getText());
            badge.showForecast(summary(today.minusDays(1), ConditionCode.CLEAR, zone).getSummary());
            assertNull(badge.summary());
        });
    }

    private static WeatherViewModel summary(LocalDate date, ConditionCode code, ZoneId zone) {
        WeatherViewModel model = new WeatherViewModel();
        new WeatherPresenter(model).prepareSuccessView(new GetWeatherOutputData("Toronto", List.of(
                new GetWeatherOutputData.Day(date, 12.0, code.name(), code)), zone));
        return model;
    }
}

package view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import entity.WeatherReport;

import interface_adapter.weather.WeatherController;
import interface_adapter.weather.WeatherPresenter;
import interface_adapter.weather.WeatherViewModel;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import use_case.weather.GetWeatherInteractor;
import use_case.weather.WeatherDataAccessInterface;

import java.awt.Component;
import java.awt.Container;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import javax.swing.JButton;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

class WeatherPanelTest {
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void rapidProfileChangesSuppressOldSuccessAndFailure(boolean failOld) throws Exception {
        CountDownLatch oldStarted = new CountDownLatch(1);
        CountDownLatch releaseOld = new CountDownLatch(1);
        List<String> calls = new ArrayList<>();
        WeatherPanel panel = panel((city, region, country) -> {
            calls.add(city);
            if (city.equals("Toronto")) {
                oldStarted.countDown();
                await(releaseOld);
                if (failOld) {
                    throw new IllegalStateException("Offline in Toronto");
                }
                return forecast(city, 1.0);
            }
            return forecast(city, 8.0);
        });
        List<String> displayed = new ArrayList<>();
        CountDownLatch latestShown = new CountDownLatch(1);
        onEdt(() -> {
            panel.compactButton().addPropertyChangeListener("text", event -> {
                String value = (String) event.getNewValue();
                displayed.add(value);
                if (value.equals("8.0 °C")) {
                    latestShown.countDown();
                }
            });
            panel.useProfileLocation("Toronto", "ON", "CA");
            return null;
        });
        try {
            await(oldStarted);
            onEdt(() -> {
                panel.useProfileLocation("Ottawa", "ON", "CA");
                panel.useProfileLocation("Vancouver", "BC", "CA");
                assertEquals("Loading weather…", panel.compactButton().getText());
                assertFalse(panel.compactButton().getToolTipText().contains("Toronto"));
                return null;
            });
        } finally {
            releaseOld.countDown();
        }
        await(latestShown);
        onEdt(() -> {
            assertEquals(List.of("Toronto", "Vancouver"), calls);
            assertEquals(List.of("Loading weather…", "8.0 °C"), displayed);
            assertTrue(panel.compactButton().getToolTipText().contains("Vancouver"));
            WeatherBadge badge = (WeatherBadge) panel.sidebarButton();
            assertEquals(WeatherReport.ConditionCode.SNOW, badge.condition());
            assertTrue(badge.getToolTipText().contains("Vancouver"));
            return null;
        });
    }

    @Test
    void newCityGoingOfflineClearsThePreviousTemperatureAndExplainsTheFailure() throws Exception {
        WeatherPanel panel = panel((city, region, country) -> {
            if (city.equals("Toronto")) {
                return forecast(city, -1.0);
            }
            throw new IllegalStateException("Could not connect. Check your internet and try again.");
        });
        CountDownLatch ready = new CountDownLatch(1);
        CountDownLatch failed = new CountDownLatch(1);
        onEdt(() -> {
            panel.compactButton().addPropertyChangeListener("text", event -> {
                if ("-1.0 °C".equals(event.getNewValue())) {
                    ready.countDown();
                } else if ("Weather unavailable".equals(event.getNewValue())) {
                    failed.countDown();
                }
            });
            panel.useProfileLocation("Toronto", "ON", "CA");
            return null;
        });
        await(ready);
        onEdt(() -> {
            panel.useProfileLocation("Ottawa", "ON", "CA");
            assertEquals("Loading weather…", panel.compactButton().getText());
            assertEquals(0, find(panel, JTable.class, t -> true).getRowCount());
            return null;
        });
        await(failed);
        onEdt(() -> {
            assertTrue(panel.compactButton().getToolTipText().contains("Check your internet"));
            assertNull(((WeatherBadge) panel.sidebarButton()).summary());
            assertEquals(WeatherReport.ConditionCode.UNKNOWN, ((WeatherBadge) panel.sidebarButton()).condition());
            assertEquals(0, find(panel, JTable.class, t -> true).getRowCount());
            return null;
        });
    }

    @Test
    void clearingProfileDuringLookupDiscardsItsResult() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        WeatherPanel panel = panel((city, region, country) -> {
            await(release);
            return forecast(city, 1.0);
        });
        CountDownLatch finished = new CountDownLatch(1);
        List<String> displayed = new ArrayList<>();
        onEdt(() -> {
            JButton search = find(panel, JButton.class, b -> b.getText().equals("Show 7-day forecast"));
            search.addPropertyChangeListener("enabled", event -> {
                if (Boolean.TRUE.equals(event.getNewValue())) {
                    finished.countDown();
                }
            });
            panel.useProfileLocation("Toronto", "ON", "CA");
            panel.compactButton().addPropertyChangeListener("text",
                    event -> displayed.add((String) event.getNewValue()));
            panel.useProfileLocation(null, null, null);
            assertEquals("Set location", panel.compactButton().getText());
            return null;
        });
        release.countDown();
        await(finished);
        onEdt(() -> {
            assertEquals(List.of("Set location"), displayed);
            assertNull(((WeatherBadge) panel.sidebarButton()).summary());
            assertEquals(0, find(panel, JTable.class, t -> true).getRowCount());
            return null;
        });
    }

    @Test
    void restoredProfileFetchesOnFreshPanelAndManualLookupKeepsProfileHeader() throws Exception {
        WeatherPanel panel = panel((city, region, country) -> {
            assertEquals("CA", country);
            return forecast(city, city.equals("Toronto") ? 2.0 : 3.0);
        });
        CountDownLatch profileDone = new CountDownLatch(1);
        CountDownLatch manualDone = new CountDownLatch(1);
        JButton search = onEdt(() -> {
            JButton button = find(panel, JButton.class, b -> b.getText().equals("Show 7-day forecast"));
            button.addPropertyChangeListener("enabled", event -> {
                if (Boolean.TRUE.equals(event.getNewValue())) {
                    if (profileDone.getCount() > 0) {
                        profileDone.countDown();
                    } else {
                        manualDone.countDown();
                    }
                }
            });
            panel.useProfileLocation("Toronto", "ON", "CA");
            return button;
        });
        await(profileDone);
        onEdt(() -> {
            assertEquals("2.0 °C", panel.compactButton().getText());
            find(panel, JTextField.class, f -> "City".equals(f.getAccessibleContext().getAccessibleName()))
                    .setText("Ottawa");
            search.doClick();
            return null;
        });
        await(manualDone);
        onEdt(() -> {
            assertEquals("3.0 °C", find(panel, JTable.class, t -> true).getValueAt(0, 2));
            assertEquals("2.0 °C", panel.compactButton().getText());
            assertTrue(panel.compactButton().getToolTipText().contains("Toronto"));
            assertEquals("Toronto", ((WeatherBadge) panel.sidebarButton()).summary().location);
            return null;
        });
    }

    private static WeatherPanel panel(WeatherDataAccessInterface provider) throws Exception {
        return onEdt(() -> {
            WeatherViewModel model = new WeatherViewModel();
            WeatherPresenter presenter = new WeatherPresenter(model, SwingUtilities::invokeLater);
            return new WeatherPanel(new WeatherController(new GetWeatherInteractor(provider, presenter)), model);
        });
    }

    private static List<WeatherReport> forecast(String city, double temperature) {
        return List.of(new WeatherReport(city, LocalDate.now(), temperature, "Snow",
                WeatherReport.ConditionCode.SNOW));
    }

    private static <T extends Component> T find(Container root, Class<T> type, Predicate<T> matches) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child) && matches.test(type.cast(child))) {
                return type.cast(child);
            }
            if (child instanceof Container) {
                T nested = find((Container) child, type, matches);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private static <T> T onEdt(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get(5, TimeUnit.SECONDS);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS), "Timed out waiting for forecast");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }
}

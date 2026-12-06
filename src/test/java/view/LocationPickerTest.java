package view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;

class LocationPickerTest {
    private final LocationCatalog catalog = LocationCatalog.load();
    private LocationCatalog.Country country(String code) {
        return catalog.countries.stream().filter(c -> c.code.equals(code)).findFirst().orElseThrow();
    }
    private LocationCatalog.Region region(String country, String code) {
        return country(country).regions.stream().filter(r -> r.code.equals(code)).findFirst().orElseThrow();
    }
    @Test void optionsFollowTheirParentAndChangingParentsClearsChildren() throws Exception {
        SwingUtilities.invokeAndWait(
                () -> {
                    LocationPicker picker = new LocationPicker(catalog, "", "", "");
                    assertTrue(picker.isCompleteOrEmpty());
                    assertFalse(picker.region.isEnabled());
                    assertFalse(picker.city.isEnabled());
                    assertFalse(picker.country.isEditable());
                    assertFalse(picker.region.isEditable());
                    assertFalse(picker.city.isEditable());
                    picker.country.setSelectedItem(country("CA"));
                    assertTrue(picker.region.isEnabled());
                    assertFalse(picker.city.isEnabled());
                    assertEquals(14, picker.region.getItemCount());
                    assertFalse(picker.isCompleteOrEmpty());
                    picker.region.setSelectedItem(region("CA", "ON"));
                    assertTrue(picker.city.isEnabled());
                    assertTrue(region("CA", "ON").cities.contains("Toronto"));
                    picker.city.setSelectedItem("Toronto");
                    assertTrue(picker.isCompleteOrEmpty());
                    assertEquals("CA", picker.countryCode());
                    picker.region.setSelectedItem(region("CA", "BC"));
                    assertNull(picker.city.getSelectedItem());
                    assertFalse(picker.isCompleteOrEmpty());
                    assertFalse(region("CA", "BC").cities.contains("Toronto"));
                    picker.country.setSelectedItem(country("US"));
                    assertNull(picker.region.getSelectedItem());
                    assertNull(picker.city.getSelectedItem());
                    assertFalse(picker.city.isEnabled());
                    picker.country.setSelectedIndex(0);
                    assertTrue(picker.isCompleteOrEmpty());
                    assertEquals("", picker.countryCode());
                    assertEquals("", picker.regionCode());
                    assertEquals("", picker.cityName());
                });
    }
    @Test void editRestoresValidSavedCodesAndLegacyNamesWithoutSelectingDefaults() throws Exception {
        SwingUtilities.invokeAndWait(
                () -> {
                    LocationPicker codes = new LocationPicker(catalog, "CA", "ON", "Toronto");
                    assertTrue(codes.isCompleteOrEmpty());
                    assertEquals("Toronto", codes.cityName());
                    LocationPicker names =
                            new LocationPicker(catalog, "Canada", "Ontario", "Toronto");
                    assertTrue(names.isCompleteOrEmpty());
                    assertEquals("ON", names.regionCode());
                    LocationPicker invalid =
                            new LocationPicker(catalog, "CA", "ON", "Not a real listed city");
                    assertFalse(invalid.isCompleteOrEmpty());
                    assertNull(invalid.city.getSelectedItem());
                    assertTrue(invalid.hint.getText().contains("previous location"));
                });
    }
    @Test void missingGeographicDataDoesNotInventASelection() throws Exception {
        SwingUtilities.invokeAndWait(
                () -> {
                    LocationPicker picker = new LocationPicker(catalog, "", "", "");
                    LocationCatalog.Country empty =
                            catalog.countries.stream()
                                    .filter(c -> c.regions.isEmpty())
                                    .findFirst()
                                    .orElseThrow();
                    picker.country.setSelectedItem(empty);
                    assertFalse(picker.region.isEnabled());
                    assertFalse(picker.city.isEnabled());
                    assertFalse(picker.isCompleteOrEmpty());
                    assertTrue(picker.hint.getText().contains("No regions"));
                    picker.country.setSelectedItem(country("US"));
                    picker.region.setSelectedItem(region("US", "AS"));
                    assertFalse(picker.city.isEnabled());
                    assertFalse(picker.isCompleteOrEmpty());
                    assertTrue(picker.hint.getText().contains("No cities"));
                });
    }
}

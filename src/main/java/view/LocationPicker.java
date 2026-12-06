package view;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;

import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.SwingWorker;

/** Country -> province/state -> city selection, with no free-form location input. */
final class LocationPicker extends JPanel {
    final JComboBox<LocationCatalog.Country> country = new JComboBox<>();
    final JComboBox<LocationCatalog.Region> region = new JComboBox<>();
    final JComboBox<String> city = new JComboBox<>();
    final JLabel hint = new JLabel("Loading location choices…");
    private boolean ready;
    private boolean updating;

    LocationPicker(String savedCountry, String savedRegion, String savedCity) {
        this();
        new SwingWorker<LocationCatalog, Void>() {
            @Override
            protected LocationCatalog doInBackground() {
                return LocationCatalog.load();
            }

            @Override
            protected void done() {
                try {
                    populate(get(), savedCountry, savedRegion, savedCity);
                } catch (Exception error) {
                    hint.setText("Location list unavailable. Close settings and try again.");
                }
            }
        }.execute();
    }

    /** Synchronous injection for tests; the live dialog loads data off the EDT. */
    LocationPicker(LocationCatalog catalog, String savedCountry, String savedRegion, String savedCity) {
        this();
        populate(catalog, savedCountry, savedRegion, savedCity);
    }

    private LocationPicker() {
        super(new BorderLayout(0, 10));
        setOpaque(false);
        JPanel fields = WorkspaceTheme.transparent(new GridLayout(0, 2, 12, 12));
        configure(country, "Country", "Select a country");
        configure(region, "Province / State", "Select a province / state");
        configure(city, "City", "Select a city");
        addField(fields, "Country", country);
        addField(fields, "Province / State", region);
        addField(fields, "City", city);
        country.setEnabled(false);
        region.setEnabled(false);
        city.setEnabled(false);
        country.addActionListener(
                event -> {
                    if (!updating) {
                        countryChanged();
                    }
                });
        region.addActionListener(
                event -> {
                    if (!updating) {
                        regionChanged();
                    }
                });
        city.addActionListener(
                event -> {
                    if (!updating) {
                        updateHint();
                    }
                });
        JButton clear = new JButton("Clear location");
        clear.addActionListener(
                event -> {
                    if (ready) {
                        country.setSelectedIndex(0);
                    }
                });
        JPanel bottom = WorkspaceTheme.transparent(new BorderLayout(12, 0));
        hint.setForeground(WorkspaceTheme.MUTED);
        hint.setFont(hint.getFont().deriveFont(11f));
        bottom.add(hint, BorderLayout.CENTER);
        bottom.add(clear, BorderLayout.EAST);
        add(fields, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
    }

    private static void configure(JComboBox<?> box, String name, String placeholder) {
        box.setEditable(false);
        box.setMaximumRowCount(12);
        box.getAccessibleContext().setAccessibleName(name);
        box.setPreferredSize(new Dimension(270, 38));
        box.setRenderer(
                new DefaultListCellRenderer() {
                    @Override
                    public Component getListCellRendererComponent(
                            JList<?> list,
                            Object value,
                            int index,
                            boolean selected,
                            boolean focused) {
                        super.getListCellRendererComponent(
                                list,
                                value == null ? placeholder : value,
                                index,
                                selected,
                                focused);
                        if (value == null && !selected) {
                            setForeground(WorkspaceTheme.MUTED);
                        }
                        setToolTipText(value == null ? placeholder : value.toString());
                        return this;
                    }
                });
        box.setToolTipText("Select from the list. Type a name to jump to a matching choice.");
    }
    private static void addField(JPanel panel, String text, JComboBox<?> box) {
        JLabel label = new JLabel(text);
        label.setLabelFor(box);
        panel.add(label);
        panel.add(box);
    }

    private void populate(LocationCatalog catalog, String savedCountry, String savedRegion, String savedCity) {
        updating = true;
        DefaultComboBoxModel<LocationCatalog.Country> model = new DefaultComboBoxModel<>();
        model.addElement(null);
        catalog.countries.forEach(model::addElement);
        country.setModel(model);
        country.setSelectedIndex(0);
        ready = true;
        country.setEnabled(true);
        updating = false;
        countryChanged();
        boolean restoredCountry = savedCountry.isBlank();
        for (LocationCatalog.Country option : catalog.countries) {
            if (option.code.equalsIgnoreCase(savedCountry) || option.name.equalsIgnoreCase(savedCountry)) {
                country.setSelectedItem(option);
                restoredCountry = true;
                for (LocationCatalog.Region subdivision : option.regions) {
                    if (subdivision.code.equalsIgnoreCase(savedRegion)
                            || subdivision.name.equalsIgnoreCase(savedRegion)) {
                        region.setSelectedItem(subdivision);
                        for (String cityName : subdivision.cities) {
                            if (cityName.equalsIgnoreCase(savedCity)) {
                                city.setSelectedItem(cityName);
                                break;
                            }
                        }
                        break;
                    }
                }
                break;
            }
        }
        if (!restoredCountry || (!savedCity.isBlank() && city.getSelectedItem() == null)) {
            hint.setText(
                    "Your previous location is not listed. Please select it again or clear it.");
        }
    }

    private void countryChanged() {
        updating = true;
        DefaultComboBoxModel<LocationCatalog.Region> regions = new DefaultComboBoxModel<>();
        regions.addElement(null);
        LocationCatalog.Country selected = (LocationCatalog.Country) country.getSelectedItem();
        if (selected != null) {
            regions.addAll(selected.regions);
        }
        region.setModel(regions);
        region.setSelectedIndex(0);
        region.setEnabled(selected != null && !selected.regions.isEmpty());
        refreshCities();
        updating = false;
        updateHint();
    }
    private void regionChanged() {
        updating = true;
        refreshCities();
        updating = false;
        updateHint();
    }
    private void refreshCities() {
        LocationCatalog.Region selected = (LocationCatalog.Region) region.getSelectedItem();
        DefaultComboBoxModel<String> cities = new DefaultComboBoxModel<>();
        cities.addElement(null);
        if (selected != null) {
            cities.addAll(selected.cities);
        }
        city.setModel(cities);
        city.setSelectedIndex(0);
        city.setEnabled(selected != null && !selected.cities.isEmpty());
    }
    private void updateHint() {
        LocationCatalog.Country c = (LocationCatalog.Country) country.getSelectedItem();
        LocationCatalog.Region r = (LocationCatalog.Region) region.getSelectedItem();
        if (c == null) {
            hint.setText("Select a country first. Location is optional.");
        } else if (c.regions.isEmpty()) {
            hint.setText("No regions listed for this country. Choose another or clear location.");
        } else if (r == null) {
            hint.setText("Now select a province / state.");
        } else if (r.cities.isEmpty()) {
            hint.setText("No cities listed for this region. Choose another or clear location.");
        } else if (city.getSelectedItem() == null) {
            hint.setText("Now select a city. Type its name to jump in the list.");
        } else {
            hint.setText("Location selected. You can change it here at any time.");
        }
    }
    boolean isCompleteOrEmpty() {
        return ready
                && (country.getSelectedItem() == null
                        || (region.getSelectedItem() != null && city.getSelectedItem() != null));
    }
    String countryCode() {
        LocationCatalog.Country c = (LocationCatalog.Country) country.getSelectedItem();
        return c == null ? "" : c.code;
    }
    String regionCode() {
        LocationCatalog.Region r = (LocationCatalog.Region) region.getSelectedItem();
        return r == null ? "" : r.code;
    }

    String cityName() {
        Object c = city.getSelectedItem();
        return c == null ? "" : c.toString();
    }
}

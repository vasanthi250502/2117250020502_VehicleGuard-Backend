package com.vehicleguard.dashboard;

import java.nio.file.Path;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import com.vehicleguard.database.VehicleEventDAO;
import com.vehicleguard.model.VehicleEvent;
import com.vehicleguard.rmi.VehicleRemote;
import com.vehicleguard.server.ESP32Connection;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.util.Duration;

public class Dashboard extends Application {

    private VehicleRemote remote;
    private ESP32Connection esp32;
    private final VehicleEventDAO dao = new VehicleEventDAO();

    private final ObservableList<EventRow> historyData =
            FXCollections.observableArrayList();

    private Label distanceValue;
    private Label statusValue;
    private Label riskValue;
    private Label ledValue;
    private Label connectionValue;

    private TableView<EventRow> historyTable;

    private Button connectButton;
    private Button disconnectButton;
    private Button exportButton;

    private Timeline refreshTimeline;

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss");

    @Override
    public void start(Stage stage) {

        Label heading = new Label("VEHICLE GUARD");
        heading.setStyle(
                "-fx-font-size: 25px;" +
                "-fx-font-weight: bold;" +
                "-fx-text-fill: white;"
        );

        HBox header = new HBox(heading);
        header.setAlignment(Pos.CENTER);
        header.setPadding(new Insets(20));
        header.setStyle("-fx-background-color: #203864;");

        Label liveHeading = new Label("LIVE SENSOR READINGS");
        liveHeading.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        distanceValue = createValueLabel("Waiting...");
        statusValue = createValueLabel("Waiting...");
        riskValue = createValueLabel("Waiting...");
        ledValue = createValueLabel("Waiting...");
        connectionValue = createValueLabel("Not Connected");

        VBox liveBox = new VBox(
                15,
                liveHeading,
                createReadingRow("Distance:", distanceValue),
                createReadingRow("Vehicle Status:", statusValue),
                createReadingRow("Risk Level:", riskValue),
                createReadingRow("LED Status:", ledValue),
                createReadingRow("Connection:", connectionValue)
        );

        liveBox.setPadding(new Insets(20));
        liveBox.setStyle(
                "-fx-background-color: #f3f6fa;" +
                "-fx-background-radius: 10;"
        );

        connectButton = new Button("Connect ESP32");
        disconnectButton = new Button("Disconnect ESP32");
        exportButton = new Button("Export History to CSV");

        connectButton.setOnAction(e -> connectESP32());
        disconnectButton.setOnAction(e -> disconnectESP32());
        exportButton.setOnAction(e -> exportHistory());

        disconnectButton.setDisable(true);

        HBox buttonBox = new HBox(
                15, connectButton, disconnectButton, exportButton
        );
        buttonBox.setAlignment(Pos.CENTER);
        buttonBox.setPadding(new Insets(15));

        Label historyHeading = new Label("DANGER EVENT HISTORY");
        historyHeading.setStyle(
                "-fx-font-size: 17px;" +
                "-fx-font-weight: bold;"
        );

        historyTable = createHistoryTable();

        VBox historyBox = new VBox(
                12,
                historyHeading,
                historyTable
        );
        historyBox.setPadding(new Insets(20));
        VBox.setVgrow(historyTable, javafx.scene.layout.Priority.ALWAYS);

        VBox mainContent = new VBox(
                18,
                liveBox,
                buttonBox,
                historyBox
        );
        mainContent.setPadding(new Insets(20));

        ScrollPane scrollPane = new ScrollPane(mainContent);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background-color: #ffffff;");

        BorderPane root = new BorderPane();
        root.setTop(header);
        root.setCenter(scrollPane);

        Scene scene = new Scene(root, 1100, 750);

        stage.setTitle("VehicleGuard Dashboard");
        stage.setScene(scene);
        stage.setMaximized(true);
        stage.show();

        connectRMI();

        // Load saved DANGER records immediately.
        refreshHistory();

        // Refresh live readings and database history every 2 seconds.
        refreshTimeline = new Timeline(
                new KeyFrame(Duration.seconds(2), e -> {
                    refreshLiveReading();
                    refreshHistory();
                })
        );

        refreshTimeline.setCycleCount(Timeline.INDEFINITE);
        refreshTimeline.play();
    }

    private Label createValueLabel(String initialValue) {
        Label label = new Label(initialValue);
        label.setStyle(
                "-fx-font-size: 15px;" +
                "-fx-font-weight: bold;"
        );
        return label;
    }

    private HBox createReadingRow(String name, Label value) {
        Label title = new Label(name);
        title.setPrefWidth(150);
        title.setStyle("-fx-font-size: 14px;");

        HBox row = new HBox(15, title, value);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private TableView<EventRow> createHistoryTable() {

        TableView<EventRow> table = new TableView<>();

        table.setItems(historyData);
        table.setColumnResizePolicy(
                TableView.CONSTRAINED_RESIZE_POLICY
        );

        TableColumn<EventRow, String> idColumn =
                new TableColumn<>("Event ID");
        idColumn.setCellValueFactory(
                data -> data.getValue().eventIdProperty()
        );

        TableColumn<EventRow, String> distanceColumn =
                new TableColumn<>("Distance (cm)");
        distanceColumn.setCellValueFactory(
                data -> data.getValue().distanceProperty()
        );

        TableColumn<EventRow, String> statusColumn =
                new TableColumn<>("Vehicle Status");
        statusColumn.setCellValueFactory(
                data -> data.getValue().statusProperty()
        );

        TableColumn<EventRow, String> riskColumn =
                new TableColumn<>("Risk Level");
        riskColumn.setCellValueFactory(
                data -> data.getValue().riskProperty()
        );

        TableColumn<EventRow, String> ledColumn =
                new TableColumn<>("LED Status");
        ledColumn.setCellValueFactory(
                data -> data.getValue().ledProperty()
        );

        TableColumn<EventRow, String> timeColumn =
                new TableColumn<>("Event Time");
        timeColumn.setCellValueFactory(
                data -> data.getValue().timeProperty()
        );

        table.getColumns().addAll(
                idColumn,
                distanceColumn,
                statusColumn,
                riskColumn,
                ledColumn,
                timeColumn
        );

        table.setPlaceholder(
                new Label("No DANGER events found in database.")
        );

        table.setPrefHeight(400);
        table.setMinHeight(300);

        return table;
    }

    private void connectRMI() {
        try {
            Registry registry =
                    LocateRegistry.getRegistry("localhost", 1099);

            remote = (VehicleRemote)
                    registry.lookup("VehicleGuardService");

            System.out.println("RMI SERVER CONNECTED!");

        } catch (Exception e) {
            remote = null;
            System.err.println(
                    "RMI CONNECTION FAILED: " + e.getMessage()
            );
            showAlert(
                    Alert.AlertType.ERROR,
                    "RMI Connection",
                    "Cannot connect to RMI Server. Start RMIServer.java first."
            );
        }
    }

    private void connectESP32() {

        try {
            if (remote == null) {
                connectRMI();
            }

            if (remote == null) {
                return;
            }

            esp32 = new ESP32Connection(remote);

            boolean connected = esp32.connect("COM3");

            if (connected) {
                connectionValue.setText("ESP32 Connected");
                connectionValue.setStyle(
                        "-fx-text-fill: green; -fx-font-weight: bold;"
                );

                connectButton.setDisable(true);
                disconnectButton.setDisable(false);

            } else {
                connectionValue.setText("Connection Failed");

                showAlert(
                        Alert.AlertType.ERROR,
                        "ESP32 Connection",
                        "ESP32 connection failed. Check the COM port and close Arduino Serial Monitor."
                );
            }

        } catch (Exception e) {
            System.err.println(
                    "ESP32 CONNECTION ERROR: " + e.getMessage()
            );
            showAlert(
                    Alert.AlertType.ERROR,
                    "ESP32 Error",
                    e.getMessage()
            );
        }
    }

    private void disconnectESP32() {

        if (esp32 != null) {
            esp32.disconnect();
            esp32 = null;
        }

        connectionValue.setText("Disconnected");
        connectionValue.setStyle("-fx-text-fill: red;");

        connectButton.setDisable(false);
        disconnectButton.setDisable(true);
    }

    private void refreshLiveReading() {

        if (remote == null) {
            return;
        }

        try {
            VehicleEvent event = remote.getLatestReading();

            if (event == null) {
                return;
            }

            Platform.runLater(() -> {
                distanceValue.setText(
                        String.format("%.1f cm", event.getDistance())
                );

                statusValue.setText(event.getVehicleStatus());
                riskValue.setText(event.getRiskLevel());
                ledValue.setText(event.getLedStatus());

                if ("DANGER".equalsIgnoreCase(
                        event.getVehicleStatus())) {
                    statusValue.setStyle(
                            "-fx-text-fill: red; -fx-font-weight: bold;"
                    );
                } else {
                    statusValue.setStyle(
                            "-fx-text-fill: green; -fx-font-weight: bold;"
                    );
                }
            });

        } catch (Exception e) {
            System.err.println(
                    "LIVE READING ERROR: " + e.getMessage()
            );
        }
    }

    private void refreshHistory() {

        try {
            List<VehicleEvent> events = dao.getAllEvents();

            ObservableList<EventRow> newRows =
                    FXCollections.observableArrayList();

            for (VehicleEvent event : events) {

                String eventTime = "";

                LocalDateTime time = event.getEventTime();

                if (time != null) {
                    eventTime = time.format(DATE_FORMAT);
                }

                newRows.add(new EventRow(
                        String.valueOf(event.getEventId()),
                        String.format("%.1f", event.getDistance()),
                        event.getVehicleStatus(),
                        event.getRiskLevel(),
                        event.getLedStatus(),
                        eventTime
                ));
            }

            Platform.runLater(() -> {
                historyData.setAll(newRows);
                System.out.println(
                        "DANGER HISTORY LOADED: "
                        + newRows.size() + " records"
                );
            });

        } catch (Exception e) {
            System.err.println(
                    "DANGER HISTORY DISPLAY ERROR: " + e.getMessage()
            );
            e.printStackTrace();
        }
    }

    private void exportHistory() {

        FileChooser chooser = new FileChooser();

        chooser.setTitle("Save DANGER Event History");

        chooser.setInitialFileName("VehicleGuard_Danger_History.csv");

        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter(
                        "CSV Files", "*.csv"
                )
        );

        java.io.File file = chooser.showSaveDialog(
                historyTable.getScene().getWindow()
        );

        if (file == null) {
            return;
        }

        try {
            Path path = file.toPath();

            if (!path.toString().toLowerCase().endsWith(".csv")) {
                path = Path.of(path.toString() + ".csv");
            }

            boolean success = dao.exportToCSV(path);

            if (success) {
                showAlert(
                        Alert.AlertType.INFORMATION,
                        "Export Successful",
                        "DANGER history exported successfully:\n" + path
                );
            } else {
                showAlert(
                        Alert.AlertType.ERROR,
                        "Export Failed",
                        "Could not export history. Check the Eclipse Console."
                );
            }

        } catch (Exception e) {
            e.printStackTrace();

            showAlert(
                    Alert.AlertType.ERROR,
                    "CSV Export Error",
                    e.getMessage()
            );
        }
    }

    private void showAlert(
            Alert.AlertType type,
            String title,
            String message) {

        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    @Override
    public void stop() {

        if (refreshTimeline != null) {
            refreshTimeline.stop();
        }

        if (esp32 != null) {
            esp32.disconnect();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }

    public static class EventRow {

        private final SimpleStringProperty eventId;
        private final SimpleStringProperty distance;
        private final SimpleStringProperty status;
        private final SimpleStringProperty risk;
        private final SimpleStringProperty led;
        private final SimpleStringProperty time;

        public EventRow(
                String eventId,
                String distance,
                String status,
                String risk,
                String led,
                String time) {

            this.eventId = new SimpleStringProperty(eventId);
            this.distance = new SimpleStringProperty(distance);
            this.status = new SimpleStringProperty(status);
            this.risk = new SimpleStringProperty(risk);
            this.led = new SimpleStringProperty(led);
            this.time = new SimpleStringProperty(time);
        }

        public SimpleStringProperty eventIdProperty() {
            return eventId;
        }

        public SimpleStringProperty distanceProperty() {
            return distance;
        }

        public SimpleStringProperty statusProperty() {
            return status;
        }

        public SimpleStringProperty riskProperty() {
            return risk;
        }

        public SimpleStringProperty ledProperty() {
            return led;
        }

        public SimpleStringProperty timeProperty() {
            return time;
        }
    }
}
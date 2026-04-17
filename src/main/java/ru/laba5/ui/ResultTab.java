package ru.laba5.ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import ru.laba5.domain.MeasurementParam;
import ru.laba5.domain.Run;
import ru.laba5.domain.RunResult;
import ru.laba5.service.RunManager;
import ru.laba5.service.RunResultManager;
import ru.laba5.storage.CsvStorage;

import java.util.List;
import java.util.Optional;

public class ResultTab extends VBox {
    private final RunManager runManager;
    private final RunResultManager resultManager;
    private final CsvStorage storage;
    private final String dataFile;
    private final String currentUser;

    private TableView<RunResult> tableView;
    private ObservableList<RunResult> data;
    private ComboBox<Run> runFilter;

    public ResultTab(RunManager runMgr, RunResultManager resMgr,
                     CsvStorage storage, String dataFile, String currentUser) {
        this.runManager = runMgr;
        this.resultManager = resMgr;
        this.storage = storage;
        this.dataFile = dataFile;
        this.currentUser = currentUser;
        initUI();
    }

    private void initUI() {
        setSpacing(10);
        setPadding(new Insets(10));

        // Фильтр по запуску
        HBox filterBox = new HBox(10);
        filterBox.setPadding(new Insets(5));
        Label filterLabel = new Label("Filter by Run:");
        runFilter = new ComboBox<>();
        runFilter.setPromptText("All Runs");
        runFilter.setOnAction(e -> refreshData());

        Button clearFilterBtn = new Button("Clear Filter");
        clearFilterBtn.setOnAction(e -> {
            runFilter.getSelectionModel().clearSelection();
            refreshData();
        });

        Button refreshRunsBtn = new Button("Refresh Runs");
        refreshRunsBtn.setOnAction(e -> refreshFilters());

        filterBox.getChildren().addAll(filterLabel, runFilter, clearFilterBtn, refreshRunsBtn);

        // Таблица
        tableView = new TableView<>();
        setupTableColumns();

        // Кнопки
        Button refreshBtn = new Button("Refresh");
        refreshBtn.setOnAction(e -> refreshData());

        Button addBtn = new Button("Add Result");
        addBtn.setOnAction(e -> showAddDialog());

        Button saveBtn = new Button("Save to CSV");
        saveBtn.setOnAction(e -> saveData());

        HBox buttonBar = new HBox(10, refreshBtn, addBtn, saveBtn);

        getChildren().addAll(filterBox, tableView, buttonBar);
        refreshFilters();
        refreshData();
    }

    private void setupTableColumns() {
        TableColumn<RunResult, Long> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(new PropertyValueFactory<>("id"));
        idCol.setPrefWidth(60);

        TableColumn<RunResult, Long> runIdCol = new TableColumn<>("Run ID");
        runIdCol.setCellValueFactory(new PropertyValueFactory<>("runId"));
        runIdCol.setPrefWidth(70);

        TableColumn<RunResult, String> paramCol = new TableColumn<>("Parameter");
        paramCol.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getParam().name()));
        paramCol.setPrefWidth(120);

        TableColumn<RunResult, Double> valueCol = new TableColumn<>("Value");
        valueCol.setCellValueFactory(new PropertyValueFactory<>("value"));
        valueCol.setPrefWidth(100);

        TableColumn<RunResult, String> unitCol = new TableColumn<>("Unit");
        unitCol.setCellValueFactory(new PropertyValueFactory<>("unit"));
        unitCol.setPrefWidth(80);

        TableColumn<RunResult, String> commentCol = new TableColumn<>("Comment");
        commentCol.setCellValueFactory(new PropertyValueFactory<>("comment"));
        commentCol.setPrefWidth(200);

        TableColumn<RunResult, String> ownerCol = new TableColumn<>("Owner");
        ownerCol.setCellValueFactory(new PropertyValueFactory<>("ownerUsername"));
        ownerCol.setPrefWidth(100);

        TableColumn<RunResult, String> createdAtCol = new TableColumn<>("Created");
        createdAtCol.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getCreatedAt().toString().substring(0, 19)));
        createdAtCol.setPrefWidth(150);

        tableView.getColumns().addAll(idCol, runIdCol, paramCol, valueCol, unitCol, commentCol, ownerCol, createdAtCol);
    }

    private void refreshFilters() {
        runFilter.getItems().clear();
        runFilter.getItems().addAll(runManager.getAll());

        // Настройка отображения Run в ComboBox
        runFilter.setCellFactory(lv -> new ListCell<Run>() {
            @Override
            protected void updateItem(Run run, boolean empty) {
                super.updateItem(run, empty);
                setText(run == null ? "" : run.getId() + " - " + run.getName());
            }
        });
        runFilter.setButtonCell(new ListCell<Run>() {
            @Override
            protected void updateItem(Run run, boolean empty) {
                super.updateItem(run, empty);
                setText(run == null ? "" : run.getId() + " - " + run.getName());
            }
        });
    }

    private void refreshData() {
        List<RunResult> results;
        Run selectedRun = runFilter.getValue();
        if (selectedRun != null) {
            results = resultManager.getByRun(selectedRun.getId());
        } else {
            results = resultManager.getAll();
        }
        data = FXCollections.observableArrayList(results);
        tableView.setItems(data);
    }

    private void showAddDialog() {
        if (runManager.getAll().isEmpty()) {
            DialogHelper.showError("Error", "No runs exist. Please create a run first.");
            return;
        }

        // Создаем диалог выбора запуска вручную
        Dialog<Run> dialog = new Dialog<>();
        dialog.setTitle("Add Result");
        dialog.setHeaderText("Select Run");

        ButtonType okButton = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okButton, ButtonType.CANCEL);

        ComboBox<Run> runCombo = new ComboBox<>();
        runCombo.getItems().addAll(runManager.getAll());

        // Отображаем ID и название
        runCombo.setCellFactory(lv -> new ListCell<Run>() {
            @Override
            protected void updateItem(Run run, boolean empty) {
                super.updateItem(run, empty);
                setText(run == null ? "" : run.getId() + " - " + run.getName());
            }
        });
        runCombo.setButtonCell(new ListCell<Run>() {
            @Override
            protected void updateItem(Run run, boolean empty) {
                super.updateItem(run, empty);
                setText(run == null ? "" : run.getId() + " - " + run.getName());
            }
        });

        dialog.getDialogPane().setContent(runCombo);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == okButton) {
                return runCombo.getValue();
            }
            return null;
        });

        Optional<Run> runResult = dialog.showAndWait();

        if (runResult.isPresent()) {
            Run run = runResult.get();

            // Выбор параметра
            String[] params = {"PH", "CONDUCTIVITY", "NITRATE"};
            Optional<String> paramResult = DialogHelper.showChoiceDialog(
                    "Add Result", "Select parameter:", params);

            if (paramResult.isPresent()) {
                MeasurementParam param = MeasurementParam.valueOf(paramResult.get());

                Optional<String> valueResult = DialogHelper.showInputDialog(
                        "Add Result", "Enter value:", "Value:");

                if (valueResult.isPresent()) {
                    try {
                        double value = Double.parseDouble(valueResult.get());

                        Optional<String> unitResult = DialogHelper.showInputDialog(
                                "Add Result", "Enter unit (e.g., mg/L, pH):", "Unit:");

                        if (unitResult.isPresent() && !unitResult.get().trim().isEmpty()) {
                            String unit = unitResult.get().trim();

                            Optional<String> commentResult = DialogHelper.showInputDialog(
                                    "Add Result", "Enter comment (optional):", "Comment:");

                            String comment = commentResult.orElse("");

                            long id = resultManager.getNextId();
                            RunResult result = new RunResult(id, run.getId(), param, value, unit, comment, currentUser);
                            resultManager.add(result);
                            refreshData();
                            saveData();
                            DialogHelper.showInfo("Success", "Result created with ID: " + id);
                        }
                    } catch (NumberFormatException e) {
                        DialogHelper.showError("Error", "Value must be a number");
                    } catch (Exception e) {
                        DialogHelper.showError("Error", e.getMessage());
                    }
                }
            }
        }
    }

    private void saveData() {
        try {
            storage.save(java.nio.file.Paths.get(dataFile), null, runManager, resultManager);
        } catch (Exception e) {
            DialogHelper.showError("Save Error", "Failed to save data: " + e.getMessage());
        }
    }
}
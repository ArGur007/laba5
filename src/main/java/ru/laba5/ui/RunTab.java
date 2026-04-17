package ru.laba5.ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import ru.laba5.domain.Experiment;
import ru.laba5.domain.Run;
import ru.laba5.service.ExperimentManager;
import ru.laba5.service.RunManager;
import ru.laba5.service.RunResultManager;
import ru.laba5.storage.CsvStorage;

import java.util.List;
import java.util.Optional;

public class RunTab extends VBox {
    private final ExperimentManager experimentManager;
    private final RunManager runManager;
    private final RunResultManager resultManager;
    private final CsvStorage storage;
    private final String dataFile;
    private final String currentUser;

    private TableView<Run> tableView;
    private ObservableList<Run> data;
    private ComboBox<Experiment> experimentFilter;

    public RunTab(ExperimentManager expMgr, RunManager runMgr,
                  RunResultManager resMgr, CsvStorage storage,
                  String dataFile, String currentUser) {
        this.experimentManager = expMgr;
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

        // Фильтр по эксперименту
        HBox filterBox = new HBox(10);
        filterBox.setPadding(new Insets(5));
        Label filterLabel = new Label("Filter by Experiment:");
        experimentFilter = new ComboBox<>();
        experimentFilter.setPromptText("All Experiments");
        experimentFilter.setOnAction(e -> refreshData());

        Button clearFilterBtn = new Button("Clear Filter");
        clearFilterBtn.setOnAction(e -> {
            experimentFilter.getSelectionModel().clearSelection();
            refreshData();
        });

        filterBox.getChildren().addAll(filterLabel, experimentFilter, clearFilterBtn);

        // Таблица
        tableView = new TableView<>();
        setupTableColumns();

        // Кнопки
        Button refreshBtn = new Button("Refresh");
        refreshBtn.setOnAction(e -> refreshData());

        Button addBtn = new Button("Add Run");
        addBtn.setOnAction(e -> showAddDialog());

        Button showBtn = new Button("Show Details");
        showBtn.setOnAction(e -> showRunDetails());

        Button saveBtn = new Button("Save to CSV");
        saveBtn.setOnAction(e -> saveData());

        HBox buttonBar = new HBox(10, refreshBtn, addBtn, showBtn, saveBtn);

        getChildren().addAll(filterBox, tableView, buttonBar);
        refreshFilters();
        refreshData();
    }

    private void setupTableColumns() {
        TableColumn<Run, Long> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(new PropertyValueFactory<>("id"));
        idCol.setPrefWidth(60);

        TableColumn<Run, Long> expIdCol = new TableColumn<>("Exp ID");
        expIdCol.setCellValueFactory(new PropertyValueFactory<>("experimentId"));
        expIdCol.setPrefWidth(70);

        TableColumn<Run, String> nameCol = new TableColumn<>("Run Name");
        nameCol.setCellValueFactory(new PropertyValueFactory<>("name"));
        nameCol.setPrefWidth(200);

        TableColumn<Run, String> operatorCol = new TableColumn<>("Operator");
        operatorCol.setCellValueFactory(new PropertyValueFactory<>("operatorName"));
        operatorCol.setPrefWidth(120);

        TableColumn<Run, String> createdAtCol = new TableColumn<>("Created");
        createdAtCol.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getCreatedAt().toString().substring(0, 19)));
        createdAtCol.setPrefWidth(150);

        tableView.getColumns().addAll(idCol, expIdCol, nameCol, operatorCol, createdAtCol);
    }

    private void refreshFilters() {
        experimentFilter.getItems().clear();
        experimentFilter.getItems().addAll(experimentManager.getAll());
    }

    private void refreshData() {
        List<Run> runs;
        Experiment selectedExp = experimentFilter.getValue();
        if (selectedExp != null) {
            runs = runManager.getByExperiment(selectedExp.getId());
        } else {
            runs = runManager.getAll();
        }
        data = FXCollections.observableArrayList(runs);
        tableView.setItems(data);
    }

    private void showAddDialog() {
        if (experimentManager.getAll().isEmpty()) {
            DialogHelper.showError("Error", "No experiments exist. Please create an experiment first.");
            return;
        }

        // Создаем диалог выбора эксперимента вручную
        Dialog<Experiment> dialog = new Dialog<>();
        dialog.setTitle("Add Run");
        dialog.setHeaderText("Select Experiment");

        ButtonType okButton = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okButton, ButtonType.CANCEL);

        ComboBox<Experiment> expCombo = new ComboBox<>();
        expCombo.getItems().addAll(experimentManager.getAll());

        // Отображаем ID и название
        expCombo.setCellFactory(lv -> new ListCell<Experiment>() {
            @Override
            protected void updateItem(Experiment exp, boolean empty) {
                super.updateItem(exp, empty);
                setText(exp == null ? "" : exp.getId() + " - " + exp.getName());
            }
        });
        expCombo.setButtonCell(new ListCell<Experiment>() {
            @Override
            protected void updateItem(Experiment exp, boolean empty) {
                super.updateItem(exp, empty);
                setText(exp == null ? "" : exp.getId() + " - " + exp.getName());
            }
        });

        dialog.getDialogPane().setContent(expCombo);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == okButton) {
                return expCombo.getValue();
            }
            return null;
        });

        Optional<Experiment> expResult = dialog.showAndWait();

        if (expResult.isPresent()) {
            Experiment experiment = expResult.get();

            Optional<String> nameResult = DialogHelper.showInputDialog(
                    "Add Run", "Enter run name:", "Run Name:");

            if (nameResult.isPresent() && !nameResult.get().trim().isEmpty()) {
                String name = nameResult.get().trim();

                try {
                    long id = runManager.getNextId();
                    Run run = new Run(id, experiment.getId(), name, currentUser);
                    runManager.add(run);
                    refreshFilters();
                    refreshData();
                    saveData();
                    DialogHelper.showInfo("Success", "Run created with ID: " + id);
                } catch (Exception e) {
                    DialogHelper.showError("Error", e.getMessage());
                }
            }
        }
    }

    private void showRunDetails() {
        Run selected = tableView.getSelectionModel().getSelectedItem();
        if (selected == null) {
            DialogHelper.showError("Error", "Please select a run");
            return;
        }

        int resultsCount = resultManager.getByRun(selected.getId()).size();

        StringBuilder details = new StringBuilder();
        details.append("Run #").append(selected.getId()).append("\n");
        details.append("Name: ").append(selected.getName()).append("\n");
        details.append("Experiment ID: ").append(selected.getExperimentId()).append("\n");
        details.append("Operator: ").append(selected.getOperatorName()).append("\n");
        details.append("Created: ").append(selected.getCreatedAt()).append("\n");
        details.append("Results: ").append(resultsCount).append("\n");

        DialogHelper.showInfo("Run Details", details.toString());
    }

    private void saveData() {
        try {
            storage.save(java.nio.file.Paths.get(dataFile), experimentManager, runManager, resultManager);
        } catch (Exception e) {
            DialogHelper.showError("Save Error", "Failed to save data: " + e.getMessage());
        }
    }
}
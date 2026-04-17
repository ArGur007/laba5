package ru.laba5.ui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.stage.Stage;
import ru.laba5.service.ExperimentManager;
import ru.laba5.service.RunManager;
import ru.laba5.service.RunResultManager;
import ru.laba5.storage.CsvStorage;

import java.nio.file.Path;
import java.nio.file.Paths;

public class MainApp extends Application {

    private ExperimentManager experimentManager;
    private RunManager runManager;
    private RunResultManager resultManager;
    private CsvStorage storage;
    private static final String DEFAULT_DATA_FILE = "laboratory_data.csv";
    private String currentUser;

    @Override
    public void start(Stage primaryStage) {
        experimentManager = new ExperimentManager();
        runManager = new RunManager(experimentManager);
        resultManager = new RunResultManager(runManager);
        storage = new CsvStorage();

        currentUser = DialogHelper.showUserInputDialog();
        if (currentUser == null || currentUser.trim().isEmpty()) {
            currentUser = "SYSTEM";
        }

        // Загружаем сохранённые данные
        loadData();

        TabPane tabPane = new TabPane();

        ExperimentTab experimentTab = new ExperimentTab(
                experimentManager, runManager, resultManager,
                storage, DEFAULT_DATA_FILE, currentUser
        );

        RunTab runTab = new RunTab(
                experimentManager, runManager, resultManager,
                storage, DEFAULT_DATA_FILE, currentUser
        );

        ResultTab resultTab = new ResultTab(
                runManager, resultManager,
                storage, DEFAULT_DATA_FILE, currentUser
        );

        Tab expTab = new Tab("Experiments", experimentTab);
        Tab runTabPane = new Tab("Runs", runTab);
        Tab resTab = new Tab("Results", resultTab);

        expTab.setClosable(false);
        runTabPane.setClosable(false);
        resTab.setClosable(false);

        tabPane.getTabs().addAll(expTab, runTabPane, resTab);

        Scene scene = new Scene(tabPane, 1200, 700);
        primaryStage.setTitle("Laboratory Management System - " + currentUser);
        primaryStage.setScene(scene);

        // АВТОСОХРАНЕНИЕ ПРИ ЗАКРЫТИИ
        primaryStage.setOnCloseRequest(event -> {
            saveData();
        });

        primaryStage.show();
    }

    private void loadData() {
        Path dataPath = Paths.get(DEFAULT_DATA_FILE);
        if (dataPath.toFile().exists()) {
            try {
                CsvStorage.DataContainer data = storage.load(dataPath);
                experimentManager.clear();
                runManager.clear();
                resultManager.clear();
                data.experiments.values().forEach(experimentManager::add);
                data.runs.values().forEach(runManager::add);
                data.results.values().forEach(resultManager::add);

                experimentManager.syncIdGenerator();
                runManager.syncIdGenerator();
                resultManager.syncIdGenerator();

                System.out.println("✅ Data loaded from " + DEFAULT_DATA_FILE);
            } catch (Exception e) {
                System.out.println("❌ Could not load data: " + e.getMessage());
            }
        } else {
            System.out.println("📁 No save file found. Starting with empty database.");
        }
    }

    private void saveData() {
        try {
            storage.save(Paths.get(DEFAULT_DATA_FILE), experimentManager, runManager, resultManager);
            System.out.println("💾 Data saved to " + DEFAULT_DATA_FILE);
        } catch (Exception e) {
            System.out.println("❌ Error saving data: " + e.getMessage());
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
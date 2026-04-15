package ru.laba5.storage;

import ru.laba5.domain.*;
        import ru.laba5.service.ExperimentManager;
import ru.laba5.service.RunManager;
import ru.laba5.service.RunResultManager;

import java.io.*;
        import java.nio.file.*;
        import java.time.Instant;
import java.util.*;


/**
 * Хранилище для работы с CSV файлами.
 * Формат: одна строка = одна сущность (Experiment, Run или RunResult).
 * Первая строка — заголовок.
 * Разделитель — точка с запятой (;).
 */
public class CsvStorage {

    private static final String DELIMITER = ";";
    private static final String HEADER = "type;id;experimentId;runId;name;description;ownerUsername;createdAt;updatedAt;param;value;unit;comment;operatorName";

    /**
     * Сохраняет текущие данные в CSV файл.
     * @param path путь к файлу
     * @param experimentManager менеджер экспериментов
     * @param runManager менеджер запусков
     * @param resultManager менеджер результатов
     * @throws IOException ошибка ввода-вывода
     */
    public void save(Path path,
                     ExperimentManager experimentManager,
                     RunManager runManager,
                     RunResultManager resultManager) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(path)) {
            writer.write(HEADER);
            writer.newLine();

            // Эксперименты
            for (Experiment exp : experimentManager.getAll()) {
                writer.write(toCsvLine(exp));
                writer.newLine();
            }

            // Запуски
            for (Run run : runManager.getAll()) {
                writer.write(toCsvLine(run));
                writer.newLine();
            }

            // Результаты
            for (RunResult result : resultManager.getAll()) {
                writer.write(toCsvLine(result));
                writer.newLine();
            }
        }
    }

    /**
     * Загружает данные из CSV файла.
     * @param path путь к файлу
     * @return контейнер с загруженными коллекциями (менеджеры не изменяются)
     * @throws IOException ошибка ввода-вывода
     * @throws IllegalArgumentException ошибка валидации данных
     */
    public DataContainer load(Path path) throws IOException, IllegalArgumentException {
        List<String> lines = Files.readAllLines(path);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Файл пуст");
        }
        // Проверяем заголовок
        if (!lines.getFirst().equals(HEADER)) {
            throw new IllegalArgumentException("Неверный формат заголовка");
        }

        // Временные коллекции
        Map<Long, Experiment> tempExperiments = new HashMap<>();
        Map<Long, Run> tempRuns = new HashMap<>();
        Map<Long, RunResult> tempResults = new HashMap<>();

        // Сначала загружаем все строки
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.trim().isEmpty()) continue;
            String[] parts = line.split(DELIMITER, -1);
            if (parts.length < 3) {
                throw new IllegalArgumentException("Строка " + (i+1) + " имеет недостаточно полей");
            }
            String type = parts[0];
            switch (type) {
                case "EXPERIMENT":
                    Experiment exp = parseExperiment(parts, i+1);
                    if (tempExperiments.containsKey(exp.getId())) {
                        throw new IllegalArgumentException("Дубликат ID эксперимента: " + exp.getId());
                    }
                    tempExperiments.put(exp.getId(), exp);
                    break;
                case "RUN":
                    Run run = parseRun(parts, i+1);
                    if (tempRuns.containsKey(run.getId())) {
                        throw new IllegalArgumentException("Дубликат ID запуска: " + run.getId());
                    }
                    tempRuns.put(run.getId(), run);
                    break;
                case "RESULT":
                    RunResult result = parseResult(parts, i+1);
                    if (tempResults.containsKey(result.getId())) {
                        throw new IllegalArgumentException("Дубликат ID результата: " + result.getId());
                    }
                    tempResults.put(result.getId(), result);
                    break;
                default:
                    throw new IllegalArgumentException("Неизвестный тип сущности: " + type + " в строке " + (i+1));
            }
        }

        // Проверка ссылочной целостности
        for (Run run : tempRuns.values()) {
            if (!tempExperiments.containsKey(run.getExperimentId())) {
                throw new IllegalArgumentException("Run id=" + run.getId() +
                        " ссылается на несуществующий Experiment id=" + run.getExperimentId());
            }
        }
        for (RunResult result : tempResults.values()) {
            if (!tempRuns.containsKey(result.getRunId())) {
                throw new IllegalArgumentException("RunResult id=" + result.getId() +
                        " ссылается на несуществующий Run id=" + result.getRunId());
            }
        }

        // Проверка уникальности ID (уже проверили при добавлении)
        // Всё успешно
        return new DataContainer(tempExperiments, tempRuns, tempResults);
    }

    private String toCsvLine(Experiment exp) {
        return String.join(DELIMITER,
                "EXPERIMENT",
                String.valueOf(exp.getId()),
                "",  // experimentId (не используется)
                "",  // runId (не используется)
                escape(exp.getName()),
                escape(exp.getDescription()),
                escape(exp.getOwnerUsername()),
                exp.getCreatedAt().toString(),
                exp.getUpdatedAt().toString(),
                "",  // param
                "",  // value
                "",  // unit
                "",  // comment
                ""   // operatorName
        );
    }

    private String toCsvLine(Run run) {
        return String.join(DELIMITER,
                "RUN",
                String.valueOf(run.getId()),
                String.valueOf(run.getExperimentId()),
                "",  // runId
                escape(run.getName()),
                "",  // description
                escape(run.getOperatorName()),
                run.getCreatedAt().toString(),
                "",  // updatedAt
                "",  // param
                "",  // value
                "",  // unit
                "",  // comment
                ""   // operatorName (уже есть в поле operatorName выше? Нет, это другое)
        );
    }

    private String toCsvLine(RunResult result) {
        return String.join(DELIMITER,
                "RESULT",
                String.valueOf(result.getId()),
                "",  // experimentId
                String.valueOf(result.getRunId()),
                "",  // name
                "",  // description
                escape(result.getOwnerUsername()),
                result.getCreatedAt().toString(),
                "",  // updatedAt
                result.getParam().name(),
                String.valueOf(result.getValue()),
                escape(result.getUnit()),
                escape(result.getComment()),
                ""   // operatorName
        );
    }

    private Experiment parseExperiment(String[] parts, int lineNum) {
        try {
            long id = Long.parseLong(parts[1]);
            String name = unescape(parts[4]);
            String description = unescape(parts[5]);
            String owner = unescape(parts[6]);
            Instant createdAt = Instant.parse(parts[7]);
            Instant updatedAt = Instant.parse(parts[8]);
            // Используем конструктор с датами (добавим в Experiment чуть позже)
            return new Experiment(id, name, description, owner, createdAt, updatedAt);
        } catch (Exception e) {
            throw new IllegalArgumentException("Ошибка в строке " + lineNum + ": " + e.getMessage());
        }
    }

    private Run parseRun(String[] parts, int lineNum) {
        try {
            long id = Long.parseLong(parts[1]);
            long experimentId = Long.parseLong(parts[2]);
            String name = unescape(parts[4]);
            String operator = unescape(parts[6]);
            Instant createdAt = Instant.parse(parts[7]);
            return new Run(id, experimentId, name, operator, createdAt);
        } catch (Exception e) {
            throw new IllegalArgumentException("Ошибка в строке " + lineNum + ": " + e.getMessage());
        }
    }

    private RunResult parseResult(String[] parts, int lineNum) {
        try {
            long id = Long.parseLong(parts[1]);
            long runId = Long.parseLong(parts[3]);
            String owner = unescape(parts[6]);
            Instant createdAt = Instant.parse(parts[7]);
            MeasurementParam param = MeasurementParam.valueOf(parts[9]);
            double value = Double.parseDouble(parts[10]);
            String unit = unescape(parts[11]);
            String comment = unescape(parts[12]);
            return new RunResult(id, runId, param, value, unit, comment, owner, createdAt);
        } catch (Exception e) {
            throw new IllegalArgumentException("Ошибка в строке " + lineNum + ": " + e.getMessage());
        }
    }
    private String escape(String s) {
        if (s == null) return "";
        // Замена ; на , (можно оставить как есть, но для безопасности экранируем)
        return s.replace(";", ",");
    }

    private String unescape(String s) {
        return s == null ? "" : s;
    }

    // Контейнер для загруженных данных
    public static class DataContainer {
        public final Map<Long, Experiment> experiments;
        public final Map<Long, Run> runs;
        public final Map<Long, RunResult> results;

        public DataContainer(Map<Long, Experiment> experiments,
                             Map<Long, Run> runs,
                             Map<Long, RunResult> results) {
            this.experiments = experiments;
            this.runs = runs;
            this.results = results;
        }
    }
}

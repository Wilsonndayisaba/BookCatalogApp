
import javafx.application.Application;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

public class BookCatalogApp extends Application {

    private final ObservableList<Book> books =
            FXCollections.observableArrayList();

    private FilteredList<Book> filteredBooks;

    private final TableView<Book> table = new TableView<>();

    private final TextField isbnField = new TextField();
    private final TextField titleField = new TextField();
    private final TextField authorField = new TextField();
    private final TextField searchField = new TextField();

    private final Label statusLabel = new Label("Ready.");

    private final Path catalogFile = Path.of(
            System.getProperty("user.home"),
            "book-catalog.csv"
    );

    @Override
    public void start(Stage stage) {

        filteredBooks = new FilteredList<>(books, book -> true);

        configureTable();

        VBox form = createBookForm();
        HBox managementButtons = createManagementButtons();
        HBox searchArea = createSearchArea();

        VBox topSection = new VBox(
                12, form, managementButtons, searchArea
        );
        topSection.setPadding(new Insets(15));

        statusLabel.setPadding(new Insets(10));

        BorderPane root = new BorderPane();
        root.setTop(topSection);
        root.setCenter(table);
        root.setBottom(statusLabel);
        root.setPadding(new Insets(10));

        Scene scene = new Scene(root, 950, 600);

        stage.setTitle("Community Library - Book Catalog");
        stage.setScene(scene);
        stage.show();

        updateStatus("Application started. Catalog file: "
                + catalogFile);
    }

    private void configureTable() {

        TableColumn<Book, String> isbnColumn =
                new TableColumn<>("ISBN");
        isbnColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().getIsbn()));

        TableColumn<Book, String> titleColumn =
                new TableColumn<>("Title");
        titleColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().getTitle()));

        TableColumn<Book, String> authorColumn =
                new TableColumn<>("Author");
        authorColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(data.getValue().getAuthor()));

        TableColumn<Book, String> availableColumn =
                new TableColumn<>("Availability");
        availableColumn.setCellValueFactory(data ->
                new ReadOnlyStringWrapper(
                        data.getValue().isAvailable()
                                ? "Available" : "Checked Out"
                ));

        table.getColumns().addAll(
                isbnColumn, titleColumn, authorColumn, availableColumn
        );

        table.setItems(filteredBooks);
        table.setPlaceholder(new Label("No books found."));
    }

    private VBox createBookForm() {

        isbnField.setPromptText("ISBN-10 or ISBN-13");
        titleField.setPromptText("Book title");
        authorField.setPromptText("Author name");

        Button addButton = new Button("Add Book");
        addButton.setOnAction(event -> addBook());

        GridPane form = new GridPane();
        form.setHgap(10);
        form.setVgap(10);

        form.add(new Label("ISBN:"), 0, 0);
        form.add(isbnField, 1, 0);

        form.add(new Label("Title:"), 0, 1);
        form.add(titleField, 1, 1);

        form.add(new Label("Author:"), 0, 2);
        form.add(authorField, 1, 2);

        form.add(addButton, 2, 1);

        VBox section = new VBox(
                8,
                new Label("ADD A NEW BOOK"),
                form
        );

        return section;
    }

    private HBox createManagementButtons() {

        Button removeButton = new Button("Remove Selected");
        Button toggleButton = new Button("Check Out / Return");
        Button saveButton = new Button("Save Catalog");
        Button loadButton = new Button("Load Catalog");

        removeButton.setOnAction(event -> removeSelectedBook());
        toggleButton.setOnAction(event -> toggleAvailability());
        saveButton.setOnAction(event -> saveCatalog());
        loadButton.setOnAction(event -> loadCatalog());

        HBox buttons = new HBox(
                10, removeButton, toggleButton, saveButton, loadButton
        );

        buttons.setAlignment(Pos.CENTER_LEFT);
        return buttons;
    }

    private HBox createSearchArea() {

        searchField.setPromptText("Search by title or author...");
        searchField.setPrefWidth(350);

        searchField.textProperty().addListener(
                (observable, oldValue, newValue) -> searchBooks(newValue)
        );

        return new HBox(
                10,
                new Label("Search:"),
                searchField
        );
    }

    private void addBook() {

        String isbn = isbnField.getText().trim();
        String title = titleField.getText().trim();
        String author = authorField.getText().trim();

        if (isbn.isEmpty()) {
            showError("ISBN cannot be empty.");
            return;
        }

        if (title.isEmpty()) {
            showError("Book title cannot be empty.");
            return;
        }

        if (author.isEmpty()) {
            showError("Author name cannot be empty.");
            return;
        }

        if (!isValidIsbn(isbn)) {
            showError("Enter a valid ISBN-10 or ISBN-13.");
            return;
        }

        for (Book book : books) {
            if (normalizeIsbn(book.getIsbn())
                    .equals(normalizeIsbn(isbn))) {
                showError("This ISBN already exists.");
                return;
            }
        }

        Book newBook = new Book(isbn, title, author, true);
        books.add(newBook);

        clearForm();
        updateStatus("Book added successfully: " + title);
    }

    private void removeSelectedBook() {

        Book selectedBook = table.getSelectionModel().getSelectedItem();

        if (selectedBook == null) {
            showError("Please select a book to remove.");
            return;
        }

        books.remove(selectedBook);
        updateStatus("Book removed: " + selectedBook.getTitle());
    }

    private void toggleAvailability() {

        Book selectedBook = table.getSelectionModel().getSelectedItem();

        if (selectedBook == null) {
            showError("Please select a book first.");
            return;
        }

        selectedBook.setAvailable(!selectedBook.isAvailable());

        table.refresh();

        String message = selectedBook.isAvailable()
                ? "Book returned successfully."
                : "Book checked out successfully.";

        updateStatus(message + " " + selectedBook.getTitle());
    }

    private void searchBooks(String keyword) {

        String search = keyword.trim().toLowerCase();

        filteredBooks.setPredicate(book ->
                search.isEmpty()
                || book.getTitle().toLowerCase().contains(search)
                || book.getAuthor().toLowerCase().contains(search)
        );

        updateStatus("Search results: "
                + filteredBooks.size() + " book(s) found.");
    }

    private void saveCatalog() {

        try (BufferedWriter writer = Files.newBufferedWriter(
                catalogFile, StandardCharsets.UTF_8)) {

            writer.write("ISBN,Title,Author,Available");
            writer.newLine();

            for (Book book : books) {

                writer.write(
                        csv(book.getIsbn()) + ","
                        + csv(book.getTitle()) + ","
                        + csv(book.getAuthor()) + ","
                        + book.isAvailable()
                );

                writer.newLine();
            }

            updateStatus("Catalog saved successfully to "
                    + catalogFile);

        } catch (IOException exception) {
            showError("Could not save catalog: "
                    + exception.getMessage());
        }
    }

    private void loadCatalog() {

        if (!Files.exists(catalogFile)) {
            showError("No saved catalog was found at: "
                    + catalogFile);
            return;
        }

        ObservableList<Book> loadedBooks =
                FXCollections.observableArrayList();

        Set<String> seenIsbns = new HashSet<>();

        try (BufferedReader reader = Files.newBufferedReader(
                catalogFile, StandardCharsets.UTF_8)) {

            String line;
            int lineNumber = 0;

            while ((line = reader.readLine()) != null) {

                lineNumber++;

                if (lineNumber == 1 && line.startsWith("ISBN,")) {
                    continue;
                }

                if (line.isBlank()) {
                    continue;
                }

                var fields = parseCsvLine(line);

                if (fields.size() != 4) {
                    throw new IOException(
                            "Invalid CSV data on line " + lineNumber
                    );
                }

                String isbn = fields.get(0);
                String title = fields.get(1);
                String author = fields.get(2);
                String availableText = fields.get(3);

                if (isbn.isBlank() || title.isBlank()
                        || author.isBlank()
                        || !isValidIsbn(isbn)
                        || !(availableText.equalsIgnoreCase("true")
                        || availableText.equalsIgnoreCase("false"))) {

                    throw new IOException(
                            "Invalid book data on line " + lineNumber
                    );
                }

                String normalized = normalizeIsbn(isbn);

                if (!seenIsbns.add(normalized)) {
                    throw new IOException(
                            "Duplicate ISBN on line " + lineNumber
                    );
                }

                loadedBooks.add(new Book(
                        isbn,
                        title,
                        author,
                        Boolean.parseBoolean(availableText)
                ));
            }

            books.setAll(loadedBooks);
            updateStatus("Catalog loaded successfully. "
                    + books.size() + " book(s) loaded.");

        } catch (IOException exception) {
            showError("Could not load catalog: "
                    + exception.getMessage());
        }
    }

    private String csv(String value) {

        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private java.util.List<String> parseCsvLine(String line)
            throws IOException {

        java.util.List<String> fields =
                new java.util.ArrayList<>();

        StringBuilder field = new StringBuilder();
        boolean insideQuotes = false;

        for (int i = 0; i < line.length(); i++) {

            char current = line.charAt(i);

            if (current == '"') {

                if (insideQuotes && i + 1 < line.length()
                        && line.charAt(i + 1) == '"') {

                    field.append('"');
                    i++;

                } else {
                    insideQuotes = !insideQuotes;
                }

            } else if (current == ',' && !insideQuotes) {

                fields.add(field.toString());
                field.setLength(0);

            } else {
                field.append(current);
            }
        }

        if (insideQuotes) {
            throw new IOException("Unclosed quotation mark in CSV.");
        }

        fields.add(field.toString());
        return fields;
    }

    private boolean isValidIsbn(String isbn) {

        String value = normalizeIsbn(isbn);

        if (value.matches("[0-9]{13}")) {

            int sum = 0;

            for (int i = 0; i < 12; i++) {
                int digit = Character.getNumericValue(value.charAt(i));
                sum += digit * (i % 2 == 0 ? 1 : 3);
            }

            int checkDigit = (10 - (sum % 10)) % 10;

            return checkDigit
                    == Character.getNumericValue(value.charAt(12));
        }

        if (value.matches("[0-9]{9}[0-9X]")) {

            int sum = 0;

            for (int i = 0; i < 10; i++) {

                int digit = value.charAt(i) == 'X'
                        ? 10
                        : Character.getNumericValue(value.charAt(i));

                sum += digit * (10 - i);
            }

            return sum % 11 == 0;
        }

        return false;
    }

    private String normalizeIsbn(String isbn) {
        return isbn.replace("-", "")
                .replace(" ", "")
                .toUpperCase();
    }

    private void clearForm() {
        isbnField.clear();
        titleField.clear();
        authorField.clear();
    }

    private void updateStatus(String message) {
        statusLabel.setText(message);
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Book Catalog");
        alert.setHeaderText("Action could not be completed");
        alert.setContentText(message);
        alert.showAndWait();

        updateStatus(message);
    }

    public static void main(String[] args) {
        launch(args);
    }
}
package com.talaatharb.leadmanager.ui.controller;

import com.talaatharb.leadmanager.entity.SalesLead;
import com.talaatharb.leadmanager.repository.LeadRepository;
import com.talaatharb.leadmanager.scraper.GithubTrendingLeadFinder;
import com.talaatharb.leadmanager.scraper.HackerNewsLeadFinder;
import com.talaatharb.leadmanager.scraper.HackerNewsSearchLeadFinder;
import com.talaatharb.leadmanager.scraper.LeadFinder;
import com.talaatharb.leadmanager.scraper.LinkedInLeadFinder;
import com.talaatharb.leadmanager.scraper.ProductHuntLeadFinder;
import com.talaatharb.leadmanager.scraper.ScraperConfig;
import com.talaatharb.leadmanager.scraper.WellfoundLeadFinder;
import com.talaatharb.leadmanager.scraper.YCombinatorLeadFinder;
import com.talaatharb.leadmanager.scripting.GroovyScriptRunner;
import com.talaatharb.leadmanager.service.BackgroundTaskService;
import com.talaatharb.leadmanager.service.LeadDiscoveryService;
import com.talaatharb.leadmanager.service.LeadSearch;
import com.talaatharb.leadmanager.tracking.LeadFinderTracker;
import com.talaatharb.leadmanager.ui.task.ScraperTask;
import com.talaatharb.leadmanager.ui.view.CodeEditorView;
import com.talaatharb.leadmanager.ui.view.GraphEditorView;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URL;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Predicate;

/**
 * Main application controller wiring together all views and services.
 */
public class MainController implements Initializable, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(MainController.class);

    @FXML private TabPane mainTabPane;

    @FXML private TableView<SalesLead> leadsTable;
    @FXML private TableColumn<SalesLead, String> colName;
    @FXML private TableColumn<SalesLead, String> colCompany;
    @FXML private TableColumn<SalesLead, String> colEmail;
    @FXML private TableColumn<SalesLead, String> colStatus;
    @FXML private TableColumn<SalesLead, String> colSource;
    @FXML private TextField tfLeadSearch;
    @FXML private ComboBox<SalesLead.LeadStatus> cbStatusFilter;

    @FXML private TextField tfName;
    @FXML private TextField tfCompany;
    @FXML private TextField tfEmail;
    @FXML private TextField tfPhone;
    @FXML private TextField tfWebsite;
    @FXML private TextField tfSource;
    @FXML private ComboBox<SalesLead.LeadStatus> cbStatus;
    @FXML private TextArea taNotes;

    @FXML private ComboBox<String> cbScraper;
    @FXML private TextArea taScraperLog;
    @FXML private Button btnCancelScraper;
    @FXML private ProgressIndicator scraperProgress;
    @FXML private Button btnRunScraper;
    @FXML private Button btnImportCandidates;
    @FXML private TextField tfSearchQuery;
    @FXML private Spinner<Integer> spLookbackDays;
    @FXML private CheckBox cbTargetProfile;
    @FXML private TextField tfAiTerms;
    @FXML private TextField tfRevenueTerms;
    @FXML private TextField tfPainTerms;
    @FXML private TableView<SalesLead> discoveryTable;
    @FXML private TextArea taEvidence;

    @FXML private BorderPane editorPane;
    @FXML private BorderPane graphPane;

    @FXML private Label statusBar;

    private LeadRepository repository;
    private GroovyScriptRunner scriptRunner;
    private LeadFinderTracker leadFinderTracker;
    private BackgroundTaskService taskService;
    private ScraperTask activeScraperTask;
    private Task<LeadDiscoveryService.ImportResult> activeImportTask;
    private boolean closed;
    private final LeadDiscoveryService discoveryService = new LeadDiscoveryService();
    private final ObservableList<SalesLead> leadData = FXCollections.observableArrayList();

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        repository = new LeadRepository();
        scriptRunner = new GroovyScriptRunner();
        leadFinderTracker = new LeadFinderTracker();
        taskService = new BackgroundTaskService();

        setupLeadsTable();
        setupStatusCombo();
        setupScraperCombo();
        setupCodeEditor();
        setupGraphEditor();
        registerBuiltInLeadFinders();
        loadLeads();
    }

    private void setupLeadsTable() {
        colName.setCellValueFactory(new PropertyValueFactory<>("name"));
        colCompany.setCellValueFactory(new PropertyValueFactory<>("company"));
        colEmail.setCellValueFactory(new PropertyValueFactory<>("email"));
        colStatus.setCellValueFactory(new PropertyValueFactory<>("status"));
        colSource.setCellValueFactory(new PropertyValueFactory<>("source"));

        FilteredList<SalesLead> filtered = new FilteredList<>(leadData);
        Runnable updateFilter = () -> filtered.setPredicate(lead ->
                LeadSearch.matchesText(lead, tfLeadSearch.getText())
                        && (cbStatusFilter.getValue() == null || lead.getStatus() == cbStatusFilter.getValue()));
        tfLeadSearch.textProperty().addListener((obs, old, value) -> updateFilter.run());
        cbStatusFilter.valueProperty().addListener((obs, old, value) -> updateFilter.run());
        cbStatusFilter.setItems(FXCollections.observableArrayList(SalesLead.LeadStatus.values()));
        SortedList<SalesLead> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(leadsTable.comparatorProperty());
        leadsTable.setItems(sorted);
        leadsTable.getSelectionModel().selectedItemProperty().addListener(
                (obs, old, selected) -> populateForm(selected));
    }

    private void setupStatusCombo() {
        cbStatus.setItems(FXCollections.observableArrayList(SalesLead.LeadStatus.values()));
        cbStatus.setValue(SalesLead.LeadStatus.NEW);
    }

    private void setupScraperCombo() {
        cbScraper.setItems(FXCollections.observableArrayList(
                builtInLeadFinders().stream().map(LeadFinder::getName).toList()));
        cbScraper.setValue("Hacker News Discussions");
        tfSearchQuery.setText(ScraperConfig.defaultConfig().getSearchQuery());
        tfSearchQuery.disableProperty().bind(cbScraper.valueProperty().isNotEqualTo("Hacker News Discussions"));
        spLookbackDays.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 3650, 365));
        spLookbackDays.disableProperty().bind(tfSearchQuery.disableProperty());
        tfAiTerms.setText(LeadSearch.AI_TERMS);
        tfRevenueTerms.setText(LeadSearch.REVENUE_TERMS);
        tfPainTerms.setText(LeadSearch.PAIN_TERMS);
        tfAiTerms.disableProperty().bind(cbTargetProfile.selectedProperty().not());
        tfRevenueTerms.disableProperty().bind(cbTargetProfile.selectedProperty().not());
        tfPainTerms.disableProperty().bind(cbTargetProfile.selectedProperty().not());

        TableColumn<SalesLead, String> name = new TableColumn<>("Candidate");
        name.setCellValueFactory(new PropertyValueFactory<>("name"));
        name.setPrefWidth(300);
        TableColumn<SalesLead, String> website = new TableColumn<>("Evidence URL");
        website.setCellValueFactory(new PropertyValueFactory<>("website"));
        website.setPrefWidth(600);
        discoveryTable.getColumns().add(name);
        discoveryTable.getColumns().add(website);
        discoveryTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        discoveryTable.getSelectionModel().selectedItemProperty().addListener((obs, old, lead) ->
                taEvidence.setText(lead == null ? "" : lead.getName() + "\n"
                        + lead.getWebsite() + "\n\n" + lead.getNotes()));
    }

    private void setupCodeEditor() {
        if (editorPane != null) {
            editorPane.setCenter(new CodeEditorView(scriptRunner, leadFinderTracker, taskService));
        }
    }

    private void setupGraphEditor() {
        if (graphPane != null) {
            graphPane.setCenter(new GraphEditorView(leadFinderTracker));
        }
    }

    private void registerBuiltInLeadFinders() {
        builtInLeadFinders().forEach(leadFinderTracker::trackJavaLeadFinder);
    }

    private List<LeadFinder> builtInLeadFinders() {
        return List.of(
                new HackerNewsSearchLeadFinder(),
                new HackerNewsLeadFinder(),
                new GithubTrendingLeadFinder(),
                new LinkedInLeadFinder(),
                new YCombinatorLeadFinder(),
                new ProductHuntLeadFinder(),
                new WellfoundLeadFinder());
    }

    @FXML
    private void handleSave() {
        SalesLead selected = leadsTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            fillFromForm(selected);
            repository.update(selected);
            log.info("Updated lead {}", selected.getId());
        } else {
            SalesLead lead = new SalesLead();
            fillFromForm(lead);
            repository.save(lead);
            leadData.add(lead);
            log.info("Saved new lead {}", lead.getId());
        }
        loadLeads();
        clearForm();
    }

    @FXML
    private void handleDelete() {
        SalesLead selected = leadsTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showAlert("No Selection", "Please select a lead to delete.");
            return;
        }
        repository.deleteById(selected.getId());
        leadData.remove(selected);
        clearForm();
        log.info("Deleted lead {}", selected.getId());
    }

    @FXML
    private void handleNew() {
        leadsTable.getSelectionModel().clearSelection();
        clearForm();
    }

    @FXML
    private void handleRunScraper() {
        if (activeScraperTask != null || activeImportTask != null) {
            taScraperLog.appendText("Discovery or import is already in progress.\n");
            return;
        }

        String scraperName = cbScraper.getValue();
        LeadFinder finder = builtInLeadFinders().stream()
                .filter(candidate -> candidate.getName().equals(scraperName)).findFirst().orElseThrow();
        ScraperConfig config;
        Predicate<SalesLead> criteria;
        try {
            ScraperConfig.Builder builder = ScraperConfig.builder();
            if (finder instanceof HackerNewsSearchLeadFinder) {
                builder.searchQuery(tfSearchQuery.getText()).lookbackDays(spLookbackDays.getValue());
            }
            config = builder.build();
            if (cbTargetProfile.isSelected()
                    && (tfAiTerms.getText().isBlank() || tfRevenueTerms.getText().isBlank()
                    || tfPainTerms.getText().isBlank())) {
                throw new IllegalArgumentException("Provide keywords for each signal group, or turn off signal filtering.");
            }
            criteria = cbTargetProfile.isSelected()
                    ? LeadSearch.keywordGroups(tfAiTerms.getText(), tfRevenueTerms.getText(), tfPainTerms.getText())
                    : lead -> true;
        } catch (IllegalArgumentException e) {
            showAlert("Invalid Search", e.getMessage());
            return;
        }
        discoveryTable.getItems().clear();
        taEvidence.clear();
        ScraperTask task = new ScraperTask(finder, config, criteria);
        activeScraperTask = task;
        btnRunScraper.setDisable(true);
        btnImportCandidates.setDisable(true);

        // Unbind from any previous task before rebinding
        scraperProgress.visibleProperty().unbind();
        scraperProgress.progressProperty().unbind();
        btnCancelScraper.disableProperty().unbind();
        if (statusBar != null) {
            statusBar.textProperty().unbind();
        }

        // Bind scraper progress indicator and cancel button
        scraperProgress.visibleProperty().bind(task.runningProperty());
        scraperProgress.progressProperty().bind(task.progressProperty());
        btnCancelScraper.disableProperty().bind(task.runningProperty().not());
        if (statusBar != null) {
            statusBar.textProperty().bind(task.messageProperty());
        }

        task.setOnScheduled(e ->
                taScraperLog.appendText("Scheduled: " + finder.getName() + "\n"));

        task.setOnSucceeded(e -> {
            LeadDiscoveryService.DiscoveryResult result = task.getValue();
            discoveryTable.getItems().setAll(result.candidates());
            String message = "Fetched " + result.fetched() + "; "
                    + result.candidates().size() + " unique signal matches. Nothing imported.";
            taScraperLog.appendText(message + "\n");
            if (result.candidates().isEmpty()) {
                taScraperLog.appendText("No matches in this bounded search. Try another query, "
                        + "a longer lookback, or adjust signal keywords.\n");
            }
            finishScraper(message);
        });

        task.setOnFailed(e -> {
            Throwable ex = task.getException();
            log.error("Scraper '{}' failed", finder.getName(), ex);
            taScraperLog.appendText("ERROR: " + errorMessage(ex) + "\n");
            finishScraper("Discovery failed. See the error in the log.");
        });

        task.setOnCancelled(e -> {
            taScraperLog.appendText("Cancelled: " + finder.getName() + "\n");
            finishScraper("Discovery cancelled. Nothing imported.");
        });

        taskService.submit(task);
    }

    private void finishScraper(String message) {
        activeScraperTask = null;
        statusBar.textProperty().unbind();
        statusBar.setText(message);
        scraperProgress.progressProperty().unbind();
        scraperProgress.visibleProperty().unbind();
        scraperProgress.setVisible(false);
        scraperProgress.setProgress(0);
        btnCancelScraper.disableProperty().unbind();
        btnCancelScraper.setDisable(true);
        btnRunScraper.setDisable(false);
        btnImportCandidates.setDisable(discoveryTable.getItems().isEmpty());
    }

    @FXML
    private void handleSelectAllCandidates() {
        discoveryTable.getSelectionModel().selectAll();
    }

    @FXML
    private void handleImportCandidates() {
        if (activeScraperTask != null || activeImportTask != null) {
            return;
        }
        List<SalesLead> selected = List.copyOf(discoveryTable.getSelectionModel().getSelectedItems());
        if (selected.isEmpty()) {
            showAlert("No Selection", "Review the evidence and select candidates to import.");
            return;
        }
        Task<LeadDiscoveryService.ImportResult> task = new Task<>() {
            @Override
            protected LeadDiscoveryService.ImportResult call() {
                return discoveryService.importCandidates(repository, selected);
            }
        };
        activeImportTask = task;
        btnRunScraper.setDisable(true);
        btnImportCandidates.setDisable(true);
        statusBar.setText("Importing reviewed candidates...");
        task.setOnSucceeded(e -> {
            var result = task.getValue();
            discoveryTable.getItems().removeAll(selected);
            loadLeads();
            String message = "Imported " + result.added() + "; skipped " + result.duplicates() + " duplicates.";
            taScraperLog.appendText(message + "\n");
            finishImport(message);
        });
        task.setOnFailed(e -> {
            log.error("Lead import failed", task.getException());
            taScraperLog.appendText("IMPORT ERROR: " + errorMessage(task.getException()) + "\n");
            finishImport("Import failed. Candidates retained for retry.");
        });
        taskService.submit(task);
    }

    private void finishImport(String message) {
        activeImportTask = null;
        btnRunScraper.setDisable(false);
        btnImportCandidates.setDisable(discoveryTable.getItems().isEmpty());
        statusBar.setText(message);
    }

    private String errorMessage(Throwable exception) {
        if (exception == null) {
            return "Unknown error.";
        }
        String message = exception.getMessage();
        if (exception.getCause() != null) {
            message += " " + exception.getCause().getMessage();
        }
        return message;
    }

    @FXML
    private void handleClearLeadFilters() {
        tfLeadSearch.clear();
        cbStatusFilter.setValue(null);
    }

    @FXML
    private void handleCancelScraper() {
        if (activeScraperTask != null) {
            activeScraperTask.cancel();
        }
    }

    private void loadLeads() {
        leadData.setAll(repository.findAll());
    }

    private void populateForm(SalesLead lead) {
        if (lead == null) {
            clearForm();
            return;
        }
        tfName.setText(lead.getName());
        tfCompany.setText(lead.getCompany());
        tfEmail.setText(lead.getEmail());
        tfPhone.setText(lead.getPhone());
        tfWebsite.setText(lead.getWebsite());
        tfSource.setText(lead.getSource());
        cbStatus.setValue(lead.getStatus());
        taNotes.setText(lead.getNotes());
    }

    private void fillFromForm(SalesLead lead) {
        lead.setName(tfName.getText());
        lead.setCompany(tfCompany.getText());
        lead.setEmail(tfEmail.getText());
        lead.setPhone(tfPhone.getText());
        lead.setWebsite(tfWebsite.getText());
        lead.setSource(tfSource.getText());
        lead.setStatus(cbStatus.getValue());
        lead.setNotes(taNotes.getText());
    }

    private void clearForm() {
        tfName.clear();
        tfCompany.clear();
        tfEmail.clear();
        tfPhone.clear();
        tfWebsite.clear();
        tfSource.clear();
        cbStatus.setValue(SalesLead.LeadStatus.NEW);
        taNotes.clear();
    }

    @FXML
    private void handleExit() {
        close();
        javafx.application.Platform.exit();
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        if (activeScraperTask != null) {
            activeScraperTask.cancel();
        }
        if (activeImportTask != null) {
            activeImportTask.cancel(false);
        }
        if (taskService != null) {
            taskService.close();
        }
        if (leadFinderTracker != null) {
            leadFinderTracker.close();
        }
        if (repository != null) {
            repository.close();
        }
    }

    private void showAlert(String title, String msg) {
        Alert alert = new Alert(Alert.AlertType.WARNING, msg, ButtonType.OK);
        alert.setTitle(title);
        alert.showAndWait();
    }
}

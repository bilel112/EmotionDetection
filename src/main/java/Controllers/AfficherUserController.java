package Controllers;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import models.User;
import services.UserService;

import java.io.IOException;
import java.sql.SQLException;

public class AfficherUserController {

    @FXML
    private TableColumn<User, Integer> ageCol;

    @FXML
    private TableColumn<User, String> nomCol;

    @FXML
    private TableColumn<User, String> prenomCol;

    @FXML
    private Button goToAdd;

    @FXML
    private Button goToLogin;

    @FXML
    private TableView<User> tableView;

    @FXML
    private Label errorLabel;

    @FXML
    void initialize() {
        try {
            UserService userService = new UserService();
            ObservableList<User> users = FXCollections.observableArrayList(userService.getAll());
            tableView.setItems(users);
            ageCol.setCellValueFactory(new PropertyValueFactory<>("age"));
            nomCol.setCellValueFactory(new PropertyValueFactory<>("lastName")); // Nom = lastName
            prenomCol.setCellValueFactory(new PropertyValueFactory<>("firstName")); // Prénom = firstName
        } catch (SQLException e) {
            if (errorLabel != null) {
                errorLabel.setText("Failed to load users: " + e.getMessage());
            }
        } catch (Exception e) {
            if (errorLabel != null) {
                errorLabel.setText("An unexpected error occurred: " + e.getMessage());
            }
        }
    }

    @FXML
    void goToAdd(ActionEvent event) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/AjouterUser.fxml"));
            Parent root = loader.load();
            tableView.getScene().setRoot(root);
        } catch (IOException e) {
            if (errorLabel != null) {
                errorLabel.setText("Error loading Add User screen: " + e.getMessage());
            }
        }
    }

    @FXML
    void goToLogin(ActionEvent event) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/Login.fxml"));
            Parent root = loader.load();
            tableView.getScene().setRoot(root);
        } catch (IOException e) {
            if (errorLabel != null) {
                errorLabel.setText("Error loading Login screen: " + e.getMessage());
            }
        }
    }
}
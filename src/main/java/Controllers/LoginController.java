package Controllers;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import models.User;
import services.UserService;

import java.io.IOException;

public class LoginController {

    @FXML
    private TextField txtAge;

    @FXML
    private TextField txtNom;

    @FXML
    private TextField txtPrenom;

    @FXML
    private Label errorLabel;

    @FXML
    void login(ActionEvent event) {
        try {
            if (txtAge.getText().isEmpty() || txtNom.getText().isEmpty() || txtPrenom.getText().isEmpty()) {
                errorLabel.setText("Please fill in all fields.");
                return;
            }

            int age = Integer.parseInt(txtAge.getText());
            String nom = txtNom.getText();
            String prenom = txtPrenom.getText();

            UserService userService = new UserService();
            User user = userService.login(prenom, nom, age);

            if (user != null) {
                // Navigate to Camera.fxml instead of AfficherUser.fxml
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/Camera.fxml"));
                Parent root = loader.load();
                txtAge.getScene().setRoot(root);
            } else {
                errorLabel.setText("Invalid credentials. Please try again.");
            }
        } catch (NumberFormatException e) {
            errorLabel.setText("Age must be a number.");
        } catch (IOException e) {
            errorLabel.setText("Error loading the camera screen.");
        } catch (Exception e) {
            errorLabel.setText("An error occurred: " + e.getMessage());
        }
    }

    @FXML
    void goToAddUser(ActionEvent event) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/AjouterUser.fxml"));
            Parent root = loader.load();
            txtAge.getScene().setRoot(root);
        } catch (IOException e) {
            errorLabel.setText("Error loading the add user screen.");
        }
    }
}
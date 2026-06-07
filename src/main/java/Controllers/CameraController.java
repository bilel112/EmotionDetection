package Controllers;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.image.ImageView;
import utils.FaceDetectionCamera;

import java.io.IOException;

public class CameraController {

    @FXML
    private ImageView cameraView;

    @FXML
    private Button stopButton;

    @FXML
    private Button emotionButton;

    private FaceDetectionCamera camera;

    @FXML
    void initialize() {
        camera = new FaceDetectionCamera(cameraView);
        camera.start();
    }

    @FXML
    void stopCamera(ActionEvent event) {
        // Arrêter la caméra avant de changer de scène
        if (camera != null) {
            camera.stop();
        }

        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/Login.fxml"));
            Parent root = loader.load();
            cameraView.getScene().setRoot(root);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @FXML
    void openEmotionDetection(ActionEvent event) {
        // Arrêter la caméra avant de changer de scène
        if (camera != null) {
            camera.stop();
        }

        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/EmotionDetection.fxml"));
            Parent root = loader.load();
            cameraView.getScene().setRoot(root);
        } catch (IOException e) {
            e.printStackTrace();
            System.err.println("Erreur lors du chargement de EmotionDetection.fxml: " + e.getMessage());
        }
    }

    // Méthode pour nettoyer les ressources si nécessaire
    public void cleanup() {
        if (camera != null) {
            camera.stop();
        }
    }
}
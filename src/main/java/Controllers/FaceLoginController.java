package Controllers;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import models.User;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.javacv.OpenCVFrameGrabber;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.RectVector;
import org.bytedeco.opencv.opencv_core.Size;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;
import org.bytedeco.opencv.global.opencv_imgproc;
import services.UserService;
import utils.FaceDetectionCamera;

import java.io.*;

public class FaceLoginController {
    @FXML
    private ImageView cameraView;
    @FXML
    private Label errorLabel;

    private FaceDetectionCamera camera;
    private UserService userService = new UserService();
    private OpenCVFrameGrabber grabber;
    private CascadeClassifier faceCascade;
    private OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();
    private Mat capturedFace;
    private volatile boolean running = true;

    @FXML
    void initialize() {
        // Charger le fichier XML depuis les ressources
        InputStream cascadeStream = getClass().getResourceAsStream("/haarcascades/haarcascade_frontalface_default.xml");
        if (cascadeStream == null) {
            Platform.runLater(() -> errorLabel.setText("Erreur : Fichier haarcascade_frontalface_default.xml introuvable"));
            return;
        }
        try {
            File tempCascadeFile = File.createTempFile("haarcascade", ".xml");
            try (FileOutputStream fos = new FileOutputStream(tempCascadeFile)) {
                cascadeStream.transferTo(fos);
            }
            faceCascade = new CascadeClassifier(tempCascadeFile.getAbsolutePath());
            if (faceCascade.empty()) {
                tempCascadeFile.delete();
                Platform.runLater(() -> errorLabel.setText("Erreur : Échec du chargement du classificateur de visages"));
                return;
            }
            tempCascadeFile.deleteOnExit();
        } catch (IOException e) {
            Platform.runLater(() -> errorLabel.setText("Erreur : " + e.getMessage()));
            e.printStackTrace();
            return;
        }

        // Initialiser la caméra pour l'affichage
        camera = new FaceDetectionCamera(cameraView);
        camera.start();

        // Initialiser le grabber pour la capture
        boolean grabberStarted = false;
        for (int index = 0; index <= 2; index++) {
            try {
                grabber = new OpenCVFrameGrabber(index);
                grabber.start();
                grabberStarted = true;
                System.out.println("Webcam initialisée avec l'index : " + index);
                break;
            } catch (Exception e) {
                System.err.println("Échec de l'initialisation de la webcam avec l'index " + index + " : " + e.getMessage());
            }
        }
        if (!grabberStarted) {
            Platform.runLater(() -> errorLabel.setText("Erreur : Impossible d'initialiser la webcam. Vérifiez qu'elle est connectée et accessible."));
            return;
        }

        // Thread pour capturer les visages
        new Thread(() -> {
            while (running) {
                try {
                    Mat frame = converter.convert(grabber.grab());
                    if (frame != null) {
                        Mat gray = new Mat();
                        opencv_imgproc.cvtColor(frame, gray, opencv_imgproc.COLOR_BGR2GRAY);
                        RectVector faces = new RectVector();
                        faceCascade.detectMultiScale(gray, faces, 1.1, 5, 0, new Size(30, 30), new Size());
                        if (faces.size() > 0) {
                            capturedFace = new Mat(gray, faces.get(0));
                        }
                    }
                    Thread.sleep(100);
                } catch (Exception e) {
                    Platform.runLater(() -> errorLabel.setText("Erreur lors de la capture : " + e.getMessage()));
                    e.printStackTrace();
                }
            }
        }).start();
    }

    @FXML
    void captureFace(ActionEvent event) {
        if (capturedFace == null) {
            errorLabel.setText("Aucun visage détecté. Veuillez réessayer.");
            return;
        }
        try {
            User user = userService.loginWithFace(capturedFace);
            if (user != null) {
                running = false;
                grabber.stop();
                camera.stop();
                navigateToCamera();
            } else {
                errorLabel.setText("Visage non reconnu.");
            }
        } catch (Exception e) {
            errorLabel.setText("Erreur lors de la reconnaissance faciale : " + e.getMessage());
            e.printStackTrace();
        }
    }

    @FXML
    void cancel(ActionEvent event) {
        running = false;
        try {
            if (grabber != null) {
                grabber.stop();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        camera.stop();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/Login.fxml"));
            Parent root = loader.load();
            cameraView.getScene().setRoot(root);
        } catch (IOException e) {
            errorLabel.setText("Erreur lors du retour à l'écran de connexion.");
            e.printStackTrace();
        }
    }

    private void navigateToCamera() throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("/Camera.fxml"));
        Parent root = loader.load();
        cameraView.getScene().setRoot(root);
    }
}
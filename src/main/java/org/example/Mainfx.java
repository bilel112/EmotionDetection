package org.example;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.global.opencv_objdetect;
import org.bytedeco.javacpp.Loader;

public class Mainfx extends Application {

    private static Stage primaryStage;

    @Override
    public void start(Stage stage) throws Exception {
        primaryStage = stage;

        Loader.load(opencv_objdetect.class);
        Loader.load(opencv_imgproc.class);

        Parent root = FXMLLoader.load(getClass().getResource("/faceLogin.fxml"));
        stage.setTitle("Login");
        stage.setScene(new Scene(root, 800, 700));

        // Gestionnaire de fermeture de l'application
        stage.setOnCloseRequest(event -> {
            System.out.println("Fermeture de l'application...");

            // Forcer l'arrêt de tous les threads
            System.exit(0);
        });

        stage.show();
    }

    // Méthode statique pour accéder au stage principal
    public static Stage getPrimaryStage() {
        return primaryStage;
    }

    public static void main(String[] args) {
        launch(args);
    }
}
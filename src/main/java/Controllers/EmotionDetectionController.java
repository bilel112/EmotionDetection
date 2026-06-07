package Controllers;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.Stage;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.javacv.OpenCVFrameGrabber;
import org.bytedeco.opencv.opencv_core.*;
import org.bytedeco.opencv.global.opencv_imgcodecs;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;
import utils.FaceDetectionCamera;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.io.*;
import java.util.concurrent.TimeUnit;
public class EmotionDetectionController {
    @FXML
    private ImageView cameraView;
    @FXML
    private Button captureButton;
    @FXML
    private Button backButton;
    @FXML
    private Label emotionLabel;
    @FXML
    private Label errorLabel;
    @FXML
    private Label confidenceLabel;
    private FaceDetectionCamera camera;
    private OpenCVFrameGrabber grabber;
    private CascadeClassifier faceCascade;
    private OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();
    private volatile boolean running = true;
    private Mat capturedFace;
    private Mat capturedFrame;
    private Rect detectedFaceRect;
    private ObjectMapper objectMapper = new ObjectMapper();
    private String pythonCommand = null;
    @FXML
    void initialize() {
        // Charger le classificateur Haar pour la détection de visage
        InputStream cascadeStream = getClass().getResourceAsStream("/haarcascades/haarcascade_frontalface_default.xml");
        if (cascadeStream == null) {
            Platform.runLater(() -> errorLabel.setText("Erreur : Fichier haarcascade introuvable"));
            return;
        }
        try {
            File tempCascadeFile = File.createTempFile("haarcascade", ".xml");
            try (FileOutputStream fos = new FileOutputStream(tempCascadeFile)) {
                cascadeStream.transferTo(fos);
            }
            faceCascade = new CascadeClassifier(tempCascadeFile.getAbsolutePath());
            tempCascadeFile.deleteOnExit();
        } catch (IOException e) {
            Platform.runLater(() -> errorLabel.setText("Erreur : " + e.getMessage()));
            return;
        }
        // Initialiser la caméra pour la vue
        camera = new FaceDetectionCamera(cameraView);
        camera.start();
        // Initialiser le grabber pour la capture
        initializeGrabber();
        // Thread pour la détection de visage
        startFaceDetectionThread();
        // Vérifier si Python et DeepFace sont disponibles
        checkPythonEnvironment();
    }
    private void checkPythonEnvironment() {
        new Thread(() -> {
            String validPythonCmd = findValidPythonCommand();
            if (validPythonCmd != null) {
                pythonCommand = validPythonCmd;
                Platform.runLater(() -> {
                    errorLabel.setText("Python et DeepFace sont prêts!");
                    errorLabel.setStyle("-fx-text-fill: green;");
                });
            } else {
                Platform.runLater(() -> {
                    errorLabel.setText("Attention: Python ou DeepFace non disponible. Installez: pip install deepface tensorflow");
                    errorLabel.setStyle("-fx-text-fill: orange;");
                });
            }
        }).start();
    }
    private String findValidPythonCommand() {
        String[] pythonCommands = {"python", "python3", "py"};
        for (String cmd : pythonCommands) {
            try {
                // Test 1: Vérifier si Python existe
                ProcessBuilder pb1 = new ProcessBuilder(cmd, "--version");
                pb1.redirectErrorStream(true);
                Process process1 = pb1.start();
                StringBuilder output1 = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process1.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        output1.append(line);
                    }
                }
                int exitCode1 = process1.waitFor();
                if (exitCode1 == 0) {
                    System.out.println("Python trouvé avec la commande: " + cmd + " - " + output1.toString());
                    // Test 2: Vérifier DeepFace avec plus de détails
                    ProcessBuilder pb2 = new ProcessBuilder(cmd, "-c",
                            "try:\n" +
                                    " import deepface\n" +
                                    " print('DeepFace version:', deepface.__version__ if hasattr(deepface, '__version__') else 'installed')\n" +
                                    " import tensorflow as tf\n" +
                                    " print('TensorFlow version:', tf.__version__)\n" +
                                    " print('DeepFace OK')\n" +
                                    "except ImportError as e:\n" +
                                    " print('ERREUR:', str(e))\n" +
                                    " exit(1)"
                    );
                    pb2.redirectErrorStream(true);
                    Process process2 = pb2.start();
                    StringBuilder output2 = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(process2.getInputStream()))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            output2.append(line).append("\n");
                        }
                    }
                    int exitCode2 = process2.waitFor();
                    System.out.println("Test DeepFace pour " + cmd + " (code: " + exitCode2 + "): " + output2.toString());
                    if (exitCode2 == 0 && output2.toString().contains("DeepFace OK")) {
                        System.out.println("DeepFace vérifié avec succès pour: " + cmd);
                        return cmd;
                    }
                }
            } catch (Exception e) {
                System.out.println("Erreur lors du test de " + cmd + ": " + e.getMessage());
            }
        }
        return null;
    }
    private void initializeGrabber() {
        boolean grabberStarted = false;
        for (int index = 0; index <= 2; index++) {
            try {
                grabber = new OpenCVFrameGrabber(index);
                grabber.setImageWidth(640);
                grabber.setImageHeight(480);
                grabber.start();
                grabberStarted = true;
                System.out.println("Webcam initialisée avec l'index : " + index);
                break;
            } catch (Exception e) {
                System.err.println("Échec de l'initialisation de la webcam avec l'index " + index + ": " + e.getMessage());
            }
        }
        if (!grabberStarted) {
            Platform.runLater(() -> errorLabel.setText("Erreur : Impossible d'initialiser la webcam pour la capture."));
        }
    }
    private Rect findLargestFace(RectVector faces) {
        Rect largest = null;
        double maxArea = 0;
        for (int i = 0; i < faces.size(); i++) {
            Rect rect = faces.get(i);
            double area = rect.width() * rect.height();
            if (area > maxArea) {
                maxArea = area;
                largest = rect;
            }
        }
        return largest;
    }
    private void startFaceDetectionThread() {
        new Thread(() -> {
            while (running) {
                try {
                    if (grabber != null) {
                        Mat frame = converter.convert(grabber.grab());
                        if (frame != null && !frame.empty()) {
                            Mat gray = new Mat();
                            opencv_imgproc.cvtColor(frame, gray, opencv_imgproc.COLOR_BGR2GRAY);
                            RectVector faces = new RectVector();
                            faceCascade.detectMultiScale(gray, faces, 1.1, 5, 0, new Size(30, 30), new Size());
                            if (faces.size() > 0) {
                                // Prendre le plus grand visage détecté
                                Rect largestFace = findLargestFace(faces);
                                capturedFace = new Mat(frame, largestFace);
                                detectedFaceRect = largestFace;
                                capturedFrame = frame.clone();
                            }
                        }
                    }
                    Thread.sleep(100);
                } catch (Exception e) {
                    System.err.println("Erreur lors de la capture : " + e.getMessage());
                    break;
                }
            }
        }).start();
    }
    private void restartGrabber() {
        if (grabber != null) {
            try {
                grabber.stop();
                grabber.release();
            } catch (Exception e) {
                System.err.println("Erreur lors de l'arrêt du grabber : " + e.getMessage());
            }
        }
        initializeGrabber();
    }
    @FXML
    void captureAndDetectEmotion(ActionEvent event) {
        if (capturedFrame == null || detectedFaceRect == null) {
            Platform.runLater(() -> {
                errorLabel.setText("Aucun visage détecté. Positionnez-vous face à la caméra.");
                errorLabel.setStyle("-fx-text-fill: red;");
            });
            return;
        }
        if (pythonCommand == null) {
            Platform.runLater(() -> {
                errorLabel.setText("Python ou DeepFace non disponible. Installez avec: pip install deepface tensorflow");
                errorLabel.setStyle("-fx-text-fill: red;");
            });
            return;
        }
        // Désactiver le bouton pendant le traitement
        Platform.runLater(() -> {
            captureButton.setDisable(true);
            emotionLabel.setText("Analyse en cours...");
            errorLabel.setText("Traitement de l'image...");
            errorLabel.setStyle("-fx-text-fill: blue;");
        });
        // Traitement en arrière-plan
        new Thread(() -> {
            try {
                String result = detectEmotionWithDeepFace();
                Platform.runLater(() -> {
                    captureButton.setDisable(false);
                    if (result != null && !result.startsWith("Erreur")) {
                        emotionLabel.setText("Émotion : " + result);
                        errorLabel.setText("Analyse terminée avec succès!");
                        errorLabel.setStyle("-fx-text-fill: green;");
                        // Annotate and display the full frame with the emotion and face rectangle
                        displayAnnotatedImage(capturedFrame, result, detectedFaceRect);
                    } else {
                        errorLabel.setText(result != null ? result : "Erreur inconnue");
                        errorLabel.setStyle("-fx-text-fill: red;");
                        emotionLabel.setText("Émotion : Inconnue");
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    captureButton.setDisable(false);
                    errorLabel.setText("Erreur lors de la détection : " + e.getMessage());
                    errorLabel.setStyle("-fx-text-fill: red;");
                    emotionLabel.setText("Émotion : Inconnue");
                });
            }
        }).start();
    }
    private void displayAnnotatedImage(Mat frameImage, String emotion, Rect faceRect) {
        // Clone the frame image to avoid modifying the original
        Mat annotatedImage = frameImage.clone();
        // Draw rectangle around the detected face
        opencv_imgproc.rectangle(
                annotatedImage,
                new Point(faceRect.x(), faceRect.y()),
                new Point(faceRect.x() + faceRect.width(), faceRect.y() + faceRect.height()),
                new Scalar(0, 255, 0, 0), // Green color (BGR)
                2,
                opencv_imgproc.LINE_AA,
                0
        );
        // Draw the emotion text on the image
        opencv_imgproc.putText(
                annotatedImage,
                "Emotion: " + emotion,
                new Point(10, 30), // Position near top-left
                opencv_imgproc.FONT_HERSHEY_SIMPLEX,
                0.8, // Font scale
                new Scalar(0, 255, 0, 0), // Green color (BGR)
                2, // Thickness
                opencv_imgproc.LINE_AA,
                false
        );
        // Convert Mat to JavaFX Image
        OpenCVFrameConverter.ToMat matConverter = new OpenCVFrameConverter.ToMat();
        org.bytedeco.javacv.Java2DFrameConverter frameConverter = new org.bytedeco.javacv.Java2DFrameConverter();
        Frame cvFrame = matConverter.convert(annotatedImage);
        BufferedImage bufferedImage = frameConverter.getBufferedImage(cvFrame);
        Image fxImage = SwingFXUtils.toFXImage(bufferedImage, null);
        // Create a new JavaFX window to display the image
        Platform.runLater(() -> {
            Stage imageStage = new Stage();
            imageStage.setTitle("Emotion Detection Result");
            ImageView imageView = new ImageView(fxImage);
            imageView.setPreserveRatio(true);
            // Set the ImageView to match the image's natural size or a reasonable maximum
            double imageWidth = fxImage.getWidth();
            double imageHeight = fxImage.getHeight();
            double maxWidth = 800; // Standard size for full frame
            double maxHeight = 600;
            // Scale the image to fit within maxWidth x maxHeight while preserving aspect ratio
            double scale = Math.min(maxWidth / imageWidth, maxHeight / imageHeight);
            imageView.setFitWidth(imageWidth * scale);
            imageView.setFitHeight(imageHeight * scale);
            // Create a VBox to hold the ImageView
            javafx.scene.layout.VBox vbox = new javafx.scene.layout.VBox(imageView);
            vbox.setAlignment(javafx.geometry.Pos.CENTER);
            vbox.setPadding(new javafx.geometry.Insets(10));
            // Set the scene size to fit the scaled image plus padding
            Scene scene = new Scene(vbox, imageView.getFitWidth() + 20, imageView.getFitHeight() + 20);
            imageStage.setScene(scene);
            // Ensure the window is not smaller than a minimum size
            imageStage.setMinWidth(400);
            imageStage.setMinHeight(300);
            imageStage.show();
            // Release the cloned Mat to free memory
            annotatedImage.release();
        });
    }
    private String detectEmotionWithDeepFace() {
        try {
            // Sauvegarder l'image capturée dans un fichier temporaire
            File tempImageFile = File.createTempFile("captured_face", ".jpg");
            tempImageFile.deleteOnExit();
            opencv_imgcodecs.imwrite(tempImageFile.getAbsolutePath(), capturedFace);
            // Vérifier que l'image a été sauvegardée correctement
            if (!tempImageFile.exists() || tempImageFile.length() == 0) {
                return "Erreur : Impossible de sauvegarder l'image capturée";
            }
            System.out.println("Image sauvegardée: " + tempImageFile.getAbsolutePath() + " (" + tempImageFile.length() + " bytes)");
            // Préparer le script Python
            String pythonScript = preparePythonScript();
            // Exécuter le script Python
            String result = executePythonScript(pythonScript, tempImageFile.getAbsolutePath());
            // Parser le résultat JSON
            return parseEmotionResult(result);
        } catch (Exception e) {
            e.printStackTrace();
            return "Erreur lors de l'analyse : " + e.getMessage();
        }
    }
    private String preparePythonScript() throws IOException {
        // Créer le script Python temporaire
        File scriptFile = File.createTempFile("emotion_detector", ".py");
        scriptFile.deleteOnExit();
        // Script Python corrigé avec gestion des types NumPy
        String scriptContent = """
import sys
import json
import os
import numpy as np
def convert_numpy_types(obj):
    \"\"\"Convert numpy types to native Python types for JSON serialization\"\"\"
    if isinstance(obj, np.integer):
        return int(obj)
    elif isinstance(obj, np.floating):
        return float(obj)
    elif isinstance(obj, np.ndarray):
        return obj.tolist()
    elif isinstance(obj, dict):
        return {key: convert_numpy_types(value) for key, value in obj.items()}
    elif isinstance(obj, list):
        return [convert_numpy_types(item) for item in obj]
    else:
        return obj
def detect_emotion(image_path):
    try:
        print(f"Analyse de l'image: {image_path}", file=sys.stderr)
       
        if not os.path.exists(image_path):
            return {"error": f"Image non trouvée: {image_path}"}
       
        # Vérifier la taille du fichier
        file_size = os.path.getsize(image_path)
        print(f"Taille du fichier: {file_size} bytes", file=sys.stderr)
       
        if file_size == 0:
            return {"error": "Fichier image vide"}
       
        # Import et test des dépendances
        try:
            from deepface import DeepFace
            print("DeepFace importé avec succès", file=sys.stderr)
        except ImportError as e:
            return {"error": f"DeepFace non installé: {str(e)}"}
       
        try:
            import tensorflow as tf
            print(f"TensorFlow version: {tf.__version__}", file=sys.stderr)
        except ImportError as e:
            return {"error": f"TensorFlow non installé: {str(e)}"}
       
        # Analyser l'émotion
        print("Début de l'analyse avec DeepFace...", file=sys.stderr)
       
        result = DeepFace.analyze(
            img_path=image_path,
            actions=['emotion'],
            enforce_detection=False,
            detector_backend='opencv',
            silent=False
        )
       
        print("Analyse terminée", file=sys.stderr)
       
        if isinstance(result, list):
            result = result[0]
       
        emotions = result['emotion']
        dominant_emotion = result['dominant_emotion']
       
        # Traduction en français
        emotion_translation = {
            'angry': 'En colère',
            'disgust': 'Dégoût',
            'fear': 'Peur',
            'happy': 'Heureux',
            'sad': 'Triste',
            'surprise': 'Surpris',
            'neutral': 'Neutre'
        }
       
        french_emotion = emotion_translation.get(dominant_emotion.lower(), dominant_emotion)
       
        # Convert numpy types to native Python types
        result_dict = {
            "success": True,
            "dominant_emotion": french_emotion,
            "confidence": float(emotions[dominant_emotion]), # Explicit conversion
            "all_emotions": {k: float(v) for k, v in emotions.items()} # Convert all values
        }
       
        # Additional safety conversion
        result_dict = convert_numpy_types(result_dict)
       
        return result_dict
       
    except Exception as e:
        import traceback
        error_msg = f"Erreur lors de l'analyse: {str(e)}"
        print(f"ERREUR COMPLETE: {traceback.format_exc()}", file=sys.stderr)
        return {"error": error_msg}
if __name__ == "__main__":
    if len(sys.argv) < 2:
        print(json.dumps({"error": "Usage: python script.py <image_path>"}, ensure_ascii=False))
        sys.exit(1)
   
    result = detect_emotion(sys.argv[1])
   
    # Ensure all values are JSON serializable before printing
    result = convert_numpy_types(result)
    print(json.dumps(result, ensure_ascii=False))
""";
        Files.write(scriptFile.toPath(), scriptContent.getBytes("UTF-8"));
        return scriptFile.getAbsolutePath();
    }
    private String executePythonScript(String scriptPath, String imagePath) throws Exception {
        if (pythonCommand == null) {
            throw new Exception("Aucune commande Python valide trouvée");
        }
        System.out.println("Exécution: " + pythonCommand + " " + scriptPath + " " + imagePath);
        ProcessBuilder pb = new ProcessBuilder(pythonCommand, scriptPath, imagePath);
        Process process = pb.start();
        // Lire la sortie et les erreurs séparément
        StringBuilder output = new StringBuilder();
        StringBuilder errors = new StringBuilder();
        // Thread pour lire stdout
        Thread outputThread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            } catch (IOException e) {
                System.err.println("Erreur lecture stdout: " + e.getMessage());
            }
        });
        // Thread pour lire stderr
        Thread errorThread = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getErrorStream(), "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    errors.append(line).append("\n");
                    System.err.println("Python stderr: " + line); // Debug
                }
            } catch (IOException e) {
                System.err.println("Erreur lecture stderr: " + e.getMessage());
            }
        });
        outputThread.start();
        errorThread.start();
        // Attendre avec timeout
        boolean finished = process.waitFor(60, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new Exception("Le script Python a pris trop de temps à s'exécuter (timeout 60s)");
        }
        // Attendre que les threads de lecture se terminent
        outputThread.join(5000);
        errorThread.join(5000);
        int exitCode = process.exitValue();
        System.out.println("Code de sortie: " + exitCode);
        System.out.println("Sortie stdout: " + output.toString());
        System.out.println("Sortie stderr: " + errors.toString());
        if (exitCode == 0) {
            String result = output.toString().trim();
            if (result.isEmpty()) {
                throw new Exception("Script Python terminé avec succès mais aucune sortie");
            }
            return result;
        } else {
            throw new Exception("Script Python échoué (code: " + exitCode + ").\nStdout: " + output.toString() + "\nStderr: " + errors.toString());
        }
    }
    private String parseEmotionResult(String jsonResult) {
        try {
            if (jsonResult == null || jsonResult.trim().isEmpty()) {
                return "Erreur : Aucun résultat du script Python";
            }
            System.out.println("JSON reçu: " + jsonResult);
            JsonNode rootNode = objectMapper.readTree(jsonResult);
            if (rootNode.has("error")) {
                return "Erreur : " + rootNode.get("error").asText();
            }
            if (rootNode.has("success") && rootNode.get("success").asBoolean()) {
                String emotion = rootNode.get("dominant_emotion").asText();
                double confidence = rootNode.get("confidence").asDouble();
                // Mettre à jour le label de confiance sur le thread JavaFX
                Platform.runLater(() -> {
                    if (confidenceLabel != null) {
                        confidenceLabel.setText(String.format("Confiance : %.1f%%", confidence));
                    }
                });
                return emotion;
            }
            return "Erreur : Résultat invalide - " + jsonResult;
        } catch (Exception e) {
            System.err.println("Erreur lors du parsing JSON: " + e.getMessage());
            System.err.println("JSON reçu: " + jsonResult);
            return "Erreur lors du parsing : " + e.getMessage();
        }
    }
    @FXML
    void backToCamera(ActionEvent event) {
        cleanup();
        // Retourner à l'écran de la caméra
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/Camera.fxml"));
            Parent root = loader.load();
            cameraView.getScene().setRoot(root);
        } catch (IOException e) {
            // Fallback vers login
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/Login.fxml"));
                Parent root = loader.load();
                cameraView.getScene().setRoot(root);
            } catch (IOException ex) {
                Platform.runLater(() -> {
                    errorLabel.setText("Erreur lors du retour à l'écran précédent.");
                    errorLabel.setStyle("-fx-text-fill: red;");
                });
                ex.printStackTrace();
            }
        }
    }
    public void cleanup() {
        System.out.println("Fermeture de l'application...");
        running = false;
        if (camera != null) {
            camera.stop();
        }
        if (grabber != null) {
            try {
                grabber.stop();
                grabber.release();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        if (capturedFrame != null) {
            capturedFrame.release();
        }
    }
}
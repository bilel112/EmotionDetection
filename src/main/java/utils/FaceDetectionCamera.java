package utils;

import javafx.application.Platform;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.Java2DFrameConverter;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.opencv.global.opencv_core;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.global.opencv_objdetect;
import org.bytedeco.opencv.opencv_core.*;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;
import org.bytedeco.opencv.opencv_videoio.VideoCapture;
import javafx.embed.swing.SwingFXUtils;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class FaceDetectionCamera {
    private volatile boolean running = false;
    private VideoCapture capture;
    private CascadeClassifier faceCascade;
    private ImageView imageView;
    private Thread captureThread;

    public FaceDetectionCamera(ImageView imageView) {
        this.imageView = imageView;
        // Load cascade classifier, adjusting path for Windows compatibility
        String cascadePath = getClass().getResource("/haarcascades/haarcascade_frontalface_default.xml").getPath();
        if (cascadePath == null) {
            System.err.println("Cascade file not found in resources.");
            return;
        }
        if (System.getProperty("os.name").toLowerCase().contains("win")) {
            cascadePath = cascadePath.substring(1); // Remove leading slash on Windows
        }
        this.faceCascade = new CascadeClassifier(cascadePath);
        this.capture = new VideoCapture(0); // Default camera
    }

    public void start() {
        if (!capture.isOpened()) {
            System.err.println("Impossible de lire la camera.");
            return;
        }
        running = true;
        captureThread = new Thread(this::processFrames);
        captureThread.setDaemon(true);
        captureThread.start();
    }

    public void stop() {
        running = false;
        if (captureThread != null) {
            try {
                captureThread.join(1000);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
        }
        if (capture.isOpened()) {
            capture.release();
        }
    }

    private void processFrames() {
        OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();
        Java2DFrameConverter frameConverter = new Java2DFrameConverter();
        Mat frame = new Mat();
        Mat gray = new Mat();

        while (running && capture.read(frame)) {
            // Convert to grayscale
            opencv_imgproc.cvtColor(frame, gray, opencv_imgproc.COLOR_BGR2GRAY);

            // Detect faces
            RectVector faces = new RectVector();
            faceCascade.detectMultiScale(gray, faces, 1.1, 5, 0, new Size(30, 30), new Size());

            // Convert faces to list for sorting
            List<Rect> facesList = new ArrayList<>();
            for (int i = 0; i < faces.size(); i++) {
                facesList.add(faces.get(i));
            }

            // Draw rectangles and labels
            if (facesList.size() >= 2) {
                // Sort by area (w * h)
                facesList.sort(Comparator.comparingInt(rect -> rect.width() * rect.height()));

                Rect farthest = facesList.get(0);
                Rect closest = facesList.get(facesList.size() - 1);

                for (Rect face : facesList) {
                    String label = "";
                    Scalar color;
                    if (face.equals(farthest)) {
                        label = "Plus loin";
                        color = new Scalar(0, 0, 255, 0); // Red
                    } else if (face.equals(closest)) {
                        label = "Plus proche";
                        color = new Scalar(0, 255, 0, 0); // Green
                    } else {
                        color = new Scalar(255, 255, 0, 0); // Yellow
                    }

                    // Draw rectangle using two Points
                    opencv_imgproc.rectangle(frame,
                            new Point(face.x(), face.y()),
                            new Point(face.x() + face.width(), face.y() + face.height()),
                            color,
                            2,
                            opencv_imgproc.LINE_8,
                            0);

                    if (!label.isEmpty()) {
                        opencv_imgproc.putText(frame, label, new Point(face.x(), face.y() - 10),
                                opencv_imgproc.FONT_HERSHEY_SIMPLEX, 0.8, color, 2, opencv_imgproc.LINE_AA, false);
                    }
                }
            } else {
                for (int i = 0; i < faces.size(); i++) {
                    Rect face = faces.get(i);
                    opencv_imgproc.rectangle(frame,
                            new Point(face.x(), face.y()),
                            new Point(face.x() + face.width(), face.y() + face.height()),
                            new Scalar(0, 255, 255, 0), // Yellow
                            2,
                            opencv_imgproc.LINE_8,
                            0);
                    opencv_imgproc.putText(frame, "Un seul Visage detecte", new Point(face.x(), face.y() - 10),
                            opencv_imgproc.FONT_HERSHEY_SIMPLEX, 0.8, new Scalar(0, 255, 255, 0), 2, opencv_imgproc.LINE_AA, false);
                }
            }

            // Convert Mat to JavaFX Image
            Frame cvFrame = converter.convert(frame);
            BufferedImage bufferedImage = frameConverter.getBufferedImage(cvFrame);
            Image fxImage = SwingFXUtils.toFXImage(bufferedImage, null);

            // Update ImageView on JavaFX Application Thread
            Platform.runLater(() -> imageView.setImage(fxImage));
        }
    }
}
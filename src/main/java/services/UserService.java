package services;

import models.User;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.MatVector;
import org.bytedeco.opencv.opencv_core.RectVector;
import org.bytedeco.opencv.opencv_core.Size;
import org.bytedeco.opencv.opencv_face.LBPHFaceRecognizer;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.javacv.OpenCVFrameGrabber;
import org.bytedeco.opencv.global.opencv_imgproc;
import utils.MyDb;

import java.io.*;
import java.nio.IntBuffer;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class UserService implements Crud<User> {
    private Connection conn;

    public UserService() {
        this.conn = MyDb.getInstance().getConn();
    }

    @Override
    public void create(User obj) throws Exception {
        String sql = "INSERT INTO user (firstName, lastName, age, face_data) VALUES (?, ?, ?, ?)";
        PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
        stmt.setString(1, obj.getFirstName());
        stmt.setString(2, obj.getLastName());
        stmt.setInt(3, obj.getAge());
        stmt.setBytes(4, obj.getFaceData());
        stmt.executeUpdate();
        ResultSet rs = stmt.getGeneratedKeys();
        if (rs.next()) {
            obj.setId(rs.getInt(1));
        }
    }

    @Override
    public void update(User obj) throws Exception {
        String sql = "UPDATE user SET firstName = ?, lastName = ?, age = ?, face_data = ? WHERE id = ?";
        PreparedStatement stmt = conn.prepareStatement(sql);
        stmt.setString(1, obj.getFirstName());
        stmt.setString(2, obj.getLastName());
        stmt.setInt(3, obj.getAge());
        stmt.setBytes(4, obj.getFaceData());
        stmt.setInt(5, obj.getId());
        stmt.executeUpdate();
    }

    @Override
    public void delete(User obj) throws Exception {
        String sql = "DELETE FROM user WHERE id = ?";
        PreparedStatement stmt = conn.prepareStatement(sql);
        stmt.setInt(1, obj.getId());
        stmt.executeUpdate();
    }

    @Override
    public List<User> getAll() throws Exception {
        String sql = "SELECT * FROM user";
        Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery(sql);
        List<User> users = new ArrayList<>();
        while (rs.next()) {
            User user = new User();
            user.setId(rs.getInt("id"));
            user.setFirstName(rs.getString("firstName"));
            user.setLastName(rs.getString("lastName"));
            user.setAge(rs.getInt("age"));
            Blob faceBlob = rs.getBlob("face_data");
            if (faceBlob != null) {
                user.setFaceData(faceBlob.getBytes(1, (int) faceBlob.length()));
            }
            users.add(user);
        }
        return users;
    }

    public User login(String firstName, String lastName, int age) throws Exception {
        String sql = "SELECT * FROM user WHERE firstName = ? AND lastName = ? AND age = ?";
        PreparedStatement stmt = conn.prepareStatement(sql);
        stmt.setString(1, firstName);
        stmt.setString(2, lastName);
        stmt.setInt(3, age);
        ResultSet rs = stmt.executeQuery();
        if (rs.next()) {
            User user = new User();
            user.setId(rs.getInt("id"));
            user.setFirstName(rs.getString("firstName"));
            user.setLastName(rs.getString("lastName"));
            user.setAge(rs.getInt("age"));
            Blob faceBlob = rs.getBlob("face_data");
            if (faceBlob != null) {
                user.setFaceData(faceBlob.getBytes(1, (int) faceBlob.length()));
            }
            return user;
        }
        return null;
    }

    public User loginWithFace(Mat face) throws Exception {
        LBPHFaceRecognizer recognizer = LBPHFaceRecognizer.create();
        PreparedStatement ps = conn.prepareStatement("SELECT id, firstName, lastName, age, face_data FROM user WHERE face_data IS NOT NULL");
        ResultSet rs = ps.executeQuery();
        File tempFile = File.createTempFile("lbph_model", ".yml");
        while (rs.next()) {
            int userId = rs.getInt("id");
            Blob faceBlob = rs.getBlob("face_data");
            byte[] faceData = faceBlob.getBytes(1, (int) faceBlob.length());
            try (FileOutputStream fos = new FileOutputStream(tempFile)) {
                fos.write(faceData);
            }
            recognizer.read(tempFile.getAbsolutePath());
            int[] label = new int[1];
            double[] confidence = new double[1];
            recognizer.predict(face, label, confidence);
            if (confidence[0] < 50 && label[0] == userId) {
                User user = new User();
                user.setId(userId);
                user.setFirstName(rs.getString("firstName"));
                user.setLastName(rs.getString("lastName"));
                user.setAge(rs.getInt("age"));
                user.setFaceData(faceData);
                tempFile.delete();
                return user;
            }
        }
        tempFile.delete();
        return null;
    }

    public void storeFaceData(int userId, Mat face) throws Exception {
        LBPHFaceRecognizer recognizer = LBPHFaceRecognizer.create();
        Mat labels = new Mat(1, 1, org.bytedeco.opencv.global.opencv_core.CV_32SC1);
        IntBuffer labelsBuf = labels.createBuffer();
        labelsBuf.put(0, userId);
        recognizer.train(new MatVector(new Mat[]{face}), labels);
        File tempFile = File.createTempFile("lbph_model", ".yml");
        recognizer.write(tempFile.getAbsolutePath());
        byte[] faceData;
        try (FileInputStream fis = new FileInputStream(tempFile)) {
            faceData = fis.readAllBytes();
            System.out.println("Taille des données faciales : " + faceData.length + " octets");
        }
        if (faceData.length > 16_777_216) {
            throw new Exception("Données faciales trop volumineuses : " + faceData.length + " octets");
        }
        PreparedStatement ps = conn.prepareStatement("UPDATE user SET face_data = ? WHERE id = ?");
        ps.setBytes(1, faceData);
        ps.setInt(2, userId);
        ps.executeUpdate();
        tempFile.delete();
    }

    public void captureAndStoreFaceData(int userId) throws Exception {
        OpenCVFrameGrabber grabber = null;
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
            throw new Exception("Impossible d'initialiser la webcam. Vérifiez qu'elle est connectée et accessible.");
        }
        InputStream cascadeStream = getClass().getResourceAsStream("/haarcascades/haarcascade_frontalface_default.xml");
        if (cascadeStream == null) {
            throw new IOException("Fichier haarcascade_frontalface_default.xml introuvable dans les ressources");
        }
        File tempCascadeFile = File.createTempFile("haarcascade", ".xml");
        try (FileOutputStream fos = new FileOutputStream(tempCascadeFile)) {
            cascadeStream.transferTo(fos);
        }
        CascadeClassifier faceCascade = new CascadeClassifier(tempCascadeFile.getAbsolutePath());
        if (faceCascade.empty()) {
            tempCascadeFile.delete();
            throw new IOException("Échec du chargement du classificateur de visages");
        }
        OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();
        Mat frame = converter.convert(grabber.grab());
        Mat gray = new Mat();
        opencv_imgproc.cvtColor(frame, gray, opencv_imgproc.COLOR_BGR2GRAY);
        RectVector faces = new RectVector();
        faceCascade.detectMultiScale(gray, faces, 1.1, 5, 0, new Size(30, 30), new Size());
        if (faces.size() > 0) {
            Mat face = new Mat(gray, faces.get(0));
            storeFaceData(userId, face);
        } else {
            throw new Exception("Aucun visage détecté.");
        }
        grabber.stop();
        tempCascadeFile.delete();
    }
}
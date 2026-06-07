package org.example;

import com.mysql.cj.jdbc.exceptions.MysqlDataTruncation;
import models.User;
import services.UserService;

import java.util.List;

public class Main {
    public static void main(String[] args) {
        UserService userService = new UserService();
        try {
            User user = new User(20, "bolbol", "Labidi");
            userService.create(user);
            System.out.println("Utilisateur créé avec ID : " + user.getId());
            List<User> users = userService.getAll();
            boolean userExists = users.stream().anyMatch(u -> u.getId() == user.getId());
            if (!userExists) {
                throw new Exception("Utilisateur ID " + user.getId() + " introuvable");
            }
            int userId = user.getId();
            userService.captureAndStoreFaceData(userId);
            System.out.println("Données faciales enregistrées pour l'utilisateur ID : " + userId);
            System.out.println("Liste des utilisateurs : " + userService.getAll());
        } catch (MysqlDataTruncation e) {
            System.err.println("Erreur de truncation des données : " + e.getMessage());
            System.err.println("Vérifiez que la colonne face_data est de type MEDIUMBLOB ou LONGBLOB.");
            e.printStackTrace();
        } catch (Exception e) {
            System.err.println("Erreur : " + e.getMessage());
            e.printStackTrace();
        }
    }
}
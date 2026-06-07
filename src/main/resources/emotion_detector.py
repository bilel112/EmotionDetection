#!/usr/bin/env python3
"""
Script Python amélioré pour la détection d'émotions avec DeepFace
Usage: python emotion_detector.py <image_path>
"""

import sys
import json
import cv2
import numpy as np
import os
import tempfile
import base64
import logging
from pathlib import Path

# Configuration du logging
logging.basicConfig(level=logging.INFO)
logger = logging.getLogger(__name__)

def check_dependencies():
    """Vérifie que toutes les dépendances sont installées"""
    try:
        import deepface
        import tensorflow
        return True
    except ImportError as e:
        logger.error(f"Dépendance manquante: {e}")
        return False

def detect_emotion_from_image(image_path):
    """
    Détecte l'émotion dominante dans une image
    """
    try:
        # Vérifier si le fichier existe
        if not os.path.exists(image_path):
            return {"error": f"Image non trouvée: {image_path}"}

        # Vérifier les dépendances
        if not check_dependencies():
            return {"error": "DeepFace ou TensorFlow non installé"}

        # Import dynamique pour éviter les erreurs si non installé
        from deepface import DeepFace

        logger.info(f"Analyse de l'image: {image_path}")

        # Préprocessing de l'image
        img = cv2.imread(image_path)
        if img is None:
            return {"error": f"Impossible de lire l'image: {image_path}"}

        # Redimensionner si l'image est trop grande
        height, width = img.shape[:2]
        if width > 800 or height > 600:
            scale = min(800/width, 600/height)
            new_width = int(width * scale)
            new_height = int(height * scale)
            img = cv2.resize(img, (new_width, new_height))

            # Sauvegarder l'image redimensionnée
            temp_path = image_path + "_resized.jpg"
            cv2.imwrite(temp_path, img)
            image_path = temp_path

        # Analyser l'émotion avec DeepFace
        result = DeepFace.analyze(
            img_path=image_path,
            actions=['emotion'],
            enforce_detection=False,  # Continue même si aucun visage n'est détecté clairement
            detector_backend='opencv',  # Utiliser OpenCV comme détecteur
            silent=True  # Réduire les logs
        )

        # DeepFace peut retourner une liste ou un dict selon la version
        if isinstance(result, list):
            result = result[0]

        # Obtenir l'émotion dominante
        emotions = result['emotion']
        dominant_emotion = result['dominant_emotion']

        # Convertir les noms d'émotions en français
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

        # Nettoyer le fichier temporaire si créé
        if image_path.endswith("_resized.jpg"):
            try:
                os.remove(image_path)
            except:
                pass

        return {
            "success": True,
            "dominant_emotion": french_emotion,
            "dominant_emotion_en": dominant_emotion,
            "confidence": round(emotions[dominant_emotion], 2),
            "all_emotions": {k: round(v, 2) for k, v in emotions.items()},
            "face_detected": result.get('region', {}) != {}
        }

    except Exception as e:
        logger.error(f"Erreur lors de l'analyse: {str(e)}")
        return {"error": f"Erreur lors de l'analyse: {str(e)}"}

def detect_emotion_from_base64(base64_string):
    """
    Détecte l'émotion à partir d'une image encodée en base64
    """
    try:
        # Décoder l'image base64
        image_data = base64.b64decode(base64_string)

        # Créer un fichier temporaire
        with tempfile.NamedTemporaryFile(suffix='.jpg', delete=False) as temp_file:
            temp_file.write(image_data)
            temp_path = temp_file.name

        # Analyser l'émotion
        result = detect_emotion_from_image(temp_path)

        # Nettoyer le fichier temporaire
        try:
            os.unlink(temp_path)
        except:
            pass

        return result

    except Exception as e:
        logger.error(f"Erreur lors du traitement base64: {str(e)}")
        return {"error": f"Erreur lors du traitement base64: {str(e)}"}

def test_installation():
    """Teste l'installation de DeepFace"""
    try:
        from deepface import DeepFace

        # Créer une image de test simple
        test_img = np.ones((100, 100, 3), dtype=np.uint8) * 128
        test_path = "test_image.jpg"
        cv2.imwrite(test_path, test_img)

        try:
            # Test rapide
            result = DeepFace.analyze(
                img_path=test_path,
                actions=['emotion'],
                enforce_detection=False,
                silent=True
            )
            os.remove(test_path)
            return {"success": True, "message": "DeepFace fonctionne correctement"}
        except Exception as e:
            os.remove(test_path)
            return {"error": f"DeepFace ne fonctionne pas: {str(e)}"}

    except ImportError:
        return {"error": "DeepFace n'est pas installé"}

def main():
    if len(sys.argv) < 2:
        print(json.dumps({
            "error": "Usage: python emotion_detector.py <image_path_or_base64_or_test>",
            "help": "Utilisez 'test' pour tester l'installation"
        }))
        sys.exit(1)

    input_data = sys.argv[1]

    # Commande de test
    if input_data.lower() == "test":
        result = test_installation()
        print(json.dumps(result, ensure_ascii=False, indent=2))
        return

    # Vérifier si c'est un fichier ou du base64
    if os.path.exists(input_data):
        # C'est un chemin de fichier
        result = detect_emotion_from_image(input_data)
    else:
        # Supposer que c'est du base64
        result = detect_emotion_from_base64(input_data)

    # Retourner le résultat en JSON
    print(json.dumps(result, ensure_ascii=False, indent=2))

if __name__ == "__main__":
    main()
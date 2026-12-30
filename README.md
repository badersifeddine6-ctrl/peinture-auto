# Peinture Auto — Gestion du stock

Application Android hors ligne pour un magasin de peinture automobile et de fournitures de peintre. L’interface est en français et les données sont conservées sur l’appareil avec Room.

## Fonctions

- Création et modification des produits, références, catégories, prix et seuils minimums.
- Suivi des entrées et sorties, avec historique et protection contre les sorties supérieures au stock disponible.
- Indicateur de stock faible et notification de rappel de réapprovisionnement le lendemain.
- Création et enregistrement local d’une facture PDF.

## Générer l’application

Ouvrez le projet avec Android Studio ou exécutez `gradle assembleDebug` avec Java 17 et le SDK Android 35. L’APK debug est créé dans `app/build/outputs/apk/debug/app-debug.apk`.

Le workflow **Construire l’APK Android** s’exécute sur `main`, les pull requests et à la demande. Téléchargez l’APK depuis l’artefact `peinture-auto-apk-debug` de l’exécution GitHub Actions.

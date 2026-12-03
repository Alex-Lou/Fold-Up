# Fold-Up

Un gestionnaire de fichiers Android simple et joli, de la famille Kit-nNote /
MemoClock. Pas de pub, pas de compte, pas de menus à rallonge.

- **Accueil** : stockages (place libre), favoris, catégories (Photos, Vidéos,
  Musique, Documents, Téléchargements, APK), fichiers récents, recherche dans
  tout le téléphone.
- **Dossiers** : fil d'Ariane, tri (nom, date, taille), recherche dans le
  dossier, fichiers cachés à la demande, miniatures (photos, vidéos, icône des
  APK).
- **Sélection** (appui long) : Copier, Déplacer, Partager, Supprimer,
  Ouvrir avec…, Renommer, Compresser en .zip, Infos. Copier/Déplacer
  proposent les dossiers usuels en un tap (derniers utilisés, favoris,
  Téléchargements, Documents, Images, Appareil photo, Musique, Vidéos), ou
  « Autre dossier… » : l'ouvrir puis « Coller ici ».
- **Depuis WuOS** : le bouton « Photos » de son accueil ouvre Fold-Up
  directement sur toutes les photos.
- **Corbeille** 30 jours, **Faire de la place** (plus gros fichiers, doublons
  exacts), **ZIP** (voir, extraire, compresser).

## Sûr par construction

- Rien n'est jamais écrasé : un nom pris devient « nom (2).ext ».
- Supprimer = mettre à la corbeille (`<stockage>/.FoldUp/corbeille`, avec un
  `.nomedia` pour que la galerie n'y montre rien), récupérable 30 jours.
  Effacer définitivement demande toujours une confirmation.
- Un dossier ne peut pas être copié ou déplacé dans lui-même.
- Un déplacement vers un autre stockage copie tout d'abord, et ne supprime
  l'original qu'une fois la copie terminée.
- Un .zip piégé (« ../ ») est refusé, et une extraction ratée ne laisse rien.
- Doublons : même taille puis même empreinte SHA-256 (contenu identique) ; le
  plus ancien de chaque groupe est gardé.
- Après chaque opération, l'index média d'Android est mis à jour (galerie,
  musique et catégories restent justes).

## Stack

Kotlin + Jetpack Compose, natif. Seulement AndroidX et kotlinx.

```
app/src/main/java/app/foldup/
  files/    opérations sur les fichiers, corbeille, zip, doublons (pur Kotlin, testé)
  storage/  autorisation, stockages, index média, ouvrir/partager, miniatures
  state/    réglages (favoris, tri, thème) et file d'opérations en arrière-plan
  ui/       écrans Compose (mêmes tokens que Kit-nNote)
art/        la mascotte « copain-dossier » (buddy.py génère ses SVG) et l'icône
landing/    page de présentation (GitHub Pages)
```

## Autorisation

Android 11+ : « Accès à tous les fichiers » (`MANAGE_EXTERNAL_STORAGE`),
donnée une fois dans les réglages ; l'app y emmène. Android 8–10 : la
permission de stockage classique. Comme pour tous les gestionnaires de
fichiers, `Android/data` et `Android/obb` restent fermés par Android.

## Avec les autres applis

- **Choisir un fichier** : une appli qui demande un fichier (`GET_CONTENT`)
  peut passer par Fold-Up ; le fichier touché lui est rendu, en lecture seule.
- **Montrer un fichier** : une appli (MemoChat, « Voir dans Fold-Up ») envoie
  l'action `app.foldup.action.SHOW_FILE` avec le chemin absolu dans l'extra
  `app.foldup.extra.PATH`. Fold-Up ouvre son dossier, le fichier sélectionné
  (prêt pour Ouvrir avec…, Partager, Déplacer…). Seul un chemin dans un
  stockage du téléphone est suivi (`files/ShowFile.kt`) ; sinon, l'accueil.

## Développer

```bash
./gradlew testDebugUnitTest   # tests des opérations de fichiers (sur de vrais dossiers temporaires)
./gradlew assembleDebug
```

## Publier

Chaque push lance `.github/workflows/android.yml` (tests, APK signé, release).
Dernier APK : https://github.com/Alex-Lou/Fold-Up/releases/latest/download/Fold-Up.apk

Une fois : trois secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS` (*Settings → Secrets and variables → Actions*), et *Settings
→ Pages → Source : GitHub Actions* pour la landing. Garder la clé (`.jks`) en
double : sans elle, plus de mise à jour par-dessus.

## Licences

Polices Inter, Space Grotesk et Caveat : SIL Open Font License
(`FONTS-LICENSE.txt`). Illustrations : faites pour ce projet.

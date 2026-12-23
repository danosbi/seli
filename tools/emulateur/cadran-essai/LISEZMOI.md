# Cadran d'essai : les complications de Seli sur un autre cadran

Pour photographier les complications de Seli dans chaque langue (`captures.py`, groupe `complications`). Jamais publié.

1. Copier `faces/seli` dans un dossier temporaire, y remplacer `app/src/main/res/raw/watchface.xml` par celui d'ici et
   `applicationId` par `tech.bagaly.watchface.seliessai` (avec l'identifiant de Seli, le système garde les emplacements du vrai).
2. Compiler avec `assembleDebug`, puis installer sur `emulator-5554` seulement.
3. Après les captures, reposer le cadran Seli et désinstaller celui-ci. Le désinstaller aussi avant d'en installer une version aux
   emplacements différents : les fournisseurs du précédent restent en mémoire.

C'est ce cadran qui a montré le plantage du titre de largeur nulle de « Jour spécial » (23/12/2026).

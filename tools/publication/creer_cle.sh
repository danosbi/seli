#!/bin/bash
# Crée la clé d'envoi (upload key) de Seli, hors du dépôt. À lancer UNE FOIS, par Daouda, dans le Terminal :
#
#   bash tools/publication/creer_cle.sh
#
# Le mot de passe est demandé deux fois, sans s'afficher. Deux fichiers sont créés, à sauvegarder hors du Mac
# (gestionnaire de mots de passe) : ~/cles/seli-upload.jks et ~/.seli/signing.properties.
# La même clé sert à l'appli et au cadran. Elle ne sert qu'à Seli (CLAUDE.md).
set -euo pipefail
KEY="$HOME/cles/seli-upload.jks"
PROPS="$HOME/.seli/signing.properties"
JAVA_HOME="$(/usr/libexec/java_home -v 25)"

if [ -e "$KEY" ] || [ -e "$PROPS" ]; then
  echo "La clé de Seli existe déjà ($KEY ou $PROPS) : rien n'est changé."
  exit 1
fi
read -r -s -p "Mot de passe de la clé Seli (12 caractères ou plus) : " PASS; echo
read -r -s -p "Encore une fois : " AGAIN; echo
[ "$PASS" = "$AGAIN" ] || { echo "Les deux mots de passe sont différents : rien n'est créé."; exit 1; }
[ "${#PASS}" -ge 12 ] || { echo "Mot de passe trop court : rien n'est créé."; exit 1; }
# Le fichier .properties de Java échappe ces caractères : on les refuse plutôt que de casser la signature.
# LC_ALL=C : sur un Mac en français, l'intervalle « espace à ~ » suit sinon l'ordre alphabétique et refuse toutes les lettres.
LC_ALL=C
case "$PASS" in *\\*|" "*|*[!\ -~]*) echo "Évite les accents, les « \\ » et une espace au début : rien n'est créé."; exit 1;; esac

umask 077
mkdir -p "$HOME/cles" "$HOME/.seli"
# Mot de passe transmis par l'environnement : il n'apparaît pas dans la liste des processus.
SELI_PASS="$PASS" "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEY" -storetype PKCS12 -alias seli \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Seli, O=Bagaly Tech" \
  -storepass:env SELI_PASS -keypass:env SELI_PASS
printf 'storeFile=%s\nstorePassword=%s\nkeyAlias=seli\nkeyPassword=%s\n' "$KEY" "$PASS" "$PASS" > "$PROPS"
chmod 600 "$KEY" "$PROPS"
echo
echo "Clé créée. Sauvegarde maintenant hors du Mac : $KEY et son mot de passe."
echo "Ensuite : python3 tools/publication/construire.py"

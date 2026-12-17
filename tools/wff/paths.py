"""Chemins de la chaîne d'outils WFF de Seli (copiée et adaptée du dépôt voisin cadrans-montres).

Le dépôt officiel github.com/google/watchface (XSD, validateur, liste des expressions) est partagé avec
cadrans-montres dans ~/Library/Caches/cadrans-wff/watchface : il est cloné et construit s'il manque.
Variables d'environnement possibles : WFF_SPEC, ANDROID_HOME, WFF_JAVA_HOME.
"""
import os
import subprocess

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
TOOLS = os.path.join(REPO, "tools")
FACES_DIR = os.path.join(REPO, "faces")
CACHE = os.path.expanduser("~/Library/Caches/cadrans-wff")
SPEC = os.environ.get("WFF_SPEC", os.path.join(CACHE, "watchface"))
ANDROID_SDK = os.environ.get("ANDROID_HOME", os.path.expanduser("~/Library/Android/sdk"))
ADB = os.path.join(ANDROID_SDK, "platform-tools", "adb")
JAVA_HOME = os.environ.get("WFF_JAVA_HOME", "/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home")
VALIDATOR_JAR = os.path.join(SPEC, "third_party/wff/specification/validator/build/libs/wff-validator.jar")
REGISTRY = os.path.join(SPEC, "tools/dwf-validator/src/commonMain/kotlin/com/google/wear/watchface/validator/expression/VersionRegistry.kt")
FACES = ["seli", "seli24"]


def face(slug):
    return os.path.join(FACES_DIR, slug)


def env():
    return dict(os.environ, JAVA_HOME=JAVA_HOME, ANDROID_HOME=ANDROID_SDK, ANDROID_SDK_ROOT=ANDROID_SDK)


def ensure_spec():
    """Clone le dépôt officiel et construit le validateur si besoin ; renvoie le chemin du validateur."""
    if not os.path.isdir(SPEC):
        os.makedirs(os.path.dirname(SPEC), exist_ok=True)
        subprocess.run(["git", "clone", "--depth", "1", "https://github.com/google/watchface.git", SPEC], check=True)
    if not os.path.exists(VALIDATOR_JAR):
        subprocess.run(["./gradlew", "-q", ":specification:validator:executable-jar"],
                       cwd=os.path.join(SPEC, "third_party/wff"), env=env(), check=True)
    return VALIDATOR_JAR

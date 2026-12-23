# Outils

À remplir au jalon J3 : copier et adapter depuis `cadrans-montres/tools/` (`wf.py`, `lint_faces.py`, scripts émulateur).

## Cadrans payants (Aiguilles, Galet)

- `cadrans/commun.py` : projet Gradle à trois paliers, textes en cinq langues, polices, icônes ; `gen_aiguilles.py` et `gen_galet.py`
- `cadrans/mesures.py` : pixels allumés en veille, test de mémoire officiel, 0 .dex
- `contrastes.py` : contrastes de chaque cadran
- `wff/wf.py`, `wff/lint_faces.py` : les trois paliers sont vérifiés (`faces/<cadran>/textes-longs.json` : textes les plus longs)

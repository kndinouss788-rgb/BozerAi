# BOZER AI — Journal d'avancement

Dernière mise à jour : 29 novembre 2026
Branche de construction : `bozer-final-construction`

## Avancement global

**69 % de l'implémentation du produit final.**

Ce pourcentage estime le code et les composants intégrés par rapport au dossier maître complet. Il ne signifie ni que toutes les fonctions sont compilées, ni qu'elles sont validées sur un téléphone, ni qu'un APK final existe. Aucun build ou test automatisé n'a été lancé pendant cette phase de construction.

## Travail intégré dans cette branche

### SECRETARY — cycle de tâches en langage naturel (29 novembre)
- Capture naturelle des tâches avec « ajoute à ma liste », « rappelle-moi de … », « n'oublie pas de … », « ne pas oublier de … » et « je dois … ».
- La commande de fin de tâche est maintenant reliée au stockage SQLite; BOZER confirme la fin uniquement après relecture de l'état enregistré.
- Ajout du renommage avec « renomme la tâche [ancien titre] en [nouveau titre] », avec résolution de correspondance et relecture après écriture.
- Si plusieurs tâches correspondent, BOZER affiche les candidates et demande une précision au lieu de modifier une tâche au hasard.
- Les tâches peuvent maintenant recevoir un rappel daté depuis l'écran SECRETARY : le planificateur réutilise AlarmManager, la vérification des permissions, le stockage de restauration après redémarrage et une notification affichant le titre de la tâche.
- Terminer ou supprimer une tâche annule son rappel ; la date d'échéance est conservée dans SQLite tant que la tâche reste active.
- Les permissions d'alarmes exactes et de notifications sont vérifiées avant d'annoncer la programmation. Le classificateur comprend également les commandes explicites de type « rappelle-moi demain à 18 h de … » et « rappelle-moi de … demain à 18 h » ; les heures passées ou invalides ne sont pas programmées.
- Aucun téléphone, émulateur, build ou test automatisé n'a été utilisé pendant cette modification.

### DOCUMENTS — PDF et Word en local (29 novembre)
- Ajout d'un écran DOCUMENTS accessible directement depuis le Terminal.
- Génération locale de PDF multi-pages avec retour à la ligne, sauts de page et pied de page.
- Import local de DOCX standard : extraction des paragraphes textuels du document principal, avec limite de taille ; le texte importé peut être corrigé avant export.
- Export local de DOCX Open XML basique avec titre et paragraphes.
- L'utilisateur choisit chaque fichier via le sélecteur Android ; aucun accès général aux fichiers n'est demandé.
- L'extraction de texte PDF, les styles/tableaux/images DOCX, les modèles et la mise en page avancée restent à réaliser.

### Étape 1 — continuité du cœur conversationnel (29 novembre)
- Le prompt local est borné : sélection des messages récents en remontant depuis le plus récent, budget de 3 200 caractères et limite de 600 caractères par message.
- Les messages valides sont filtrés (user/assistant) avant de séparer le contexte ancien des huit derniers tours, afin d'éviter de compter les rôles non conversationnels dans la sélection.
- Le contexte ancien est compacté en trois extraits de 120 caractères au maximum chacun, sans ajouter un objectif initial redondant.
- Les souvenirs restent limités par la sélection pertinente ; le contexte récent est prioritaire.
- Changements intégrés dans ChatRepository.kt : commits c3749b4, abbc868 et e7ddc49.
- Ces modifications n'ont pas été compilées ni testées : l'étape 1 reste en cours.

### Cerveau et conversation
- Récupération de la vraie application Android Kotlin/Jetpack Compose conservée dans l'historique Git.
- Cerveau local sélectionné par défaut ; le mode distant ne se déclenche que lorsque l'utilisateur choisit explicitement « En ligne ».
- Modèle Qwen2.5-1.5B-Instruct GGUF Q4_K_M épinglé sur une révision précise, avec taille et SHA-256 attendus.
- Gestionnaire de modèle modifié pour copier le modèle depuis les assets de l'APK vers le stockage privé, vérifier son intégrité et le charger dans llama.cpp. Le téléchargement séparé au premier lancement a été retiré du nouveau chemin.
- Préparation d'un packaging qui télécharge le fichier pendant la construction, vérifie son empreinte et ajoute le binaire et la licence à l'application. Le binaire du modèle n'est pas stocké dans Git.
- Contexte natif augmenté à 2 048 tokens et plafond de génération porté à 128 tokens ; ces valeurs sont des réglages de départ, pas des mesures de performance.
- Réponses déterministes pour les salutations courtes comme « cc » pendant que le moteur local se prépare.
- Ajout de `BozerOrchestrator`, d'un registre des outils et de plans d'étapes vérifiables. Les outils non développés restent marqués comme prévus.

### Mémoire et confidentialité locale
- Historique et souvenirs explicites séparés dans SQLite.
- Consultation, correction, oubli et effacement des souvenirs.
- Export JSON manuel vers le presse-papiers.
- Récupération de souvenirs par pertinence lexicale ; un vrai RAG sémantique reste à construire.
- Journal local des actions ajouté à SQLite. Les numéros de téléphone et corps de SMS sont volontairement exclus du journal.

### Voix
- Reconnaissance vocale Android à la demande avec demande de permission micro.
- TTS Android français avec callbacks de progression par plage de caractères ; le texte prononcé peut être surligné pendant la lecture.
- Aucun mot de réveil permanent ni micro toujours ouvert.

### Actions Android
- Confirmation avant exécution.
- Ouverture d'applications, transfert au composeur et préparation de brouillon SMS sans envoi automatique.
- Alarmes Android exactes via `AlarmManager.setAlarmClock`, avec gestion des permissions exactes et notifications.
- Date relative prévue, notamment « Réveille-moi demain à 6 h 30 ».
- Stockage privé des réveils et restauration après redémarrage.
- Le journal différencie action annulée, permission manquante, ouverture demandée, brouillon préparé et réveil programmé.

### Recherche
- Recherche publique multi-sources : résultats Bing RSS et Wikipédia français en solution de secours.
- Réponses bornées en taille, déduplication, provenance et liens.
- Date affichée seulement quand la source la fournit ; BOZER ne doit jamais fabriquer une date.
- Les résultats externes sont traités comme des données non fiables.
- Le canal Bing RSS est public et non contractuel ; il peut être bloqué ou changé. Son fonctionnement réel n'a pas encore été vérifié dans l'environnement Android cible.

### Interface
- Écran conversation simplifié, orb perle/argent et apparition douce des messages.
- Logo BOZER visible à l'accueil puis masqué dès le début de la conversation.
- Menu supérieur avec historique, Terminal, nouvelle conversation et réglages.
- Terminal inférieur accessible avec « + » et double tapotement dans la zone de saisie.
- Écran dédié de réglages : cerveau/réseau, voix, mémoire, confidentialité, permissions, bulle flottante, stockage, journal des actions et diagnostic.
- Le Terminal présente des intentions ; ses raccourcis ne sont pas vendus comme sept modules complets.

## État des phases du dossier maître

| Phase | État de code actuel | Travail restant majeur |
|---|---|---|
| P0 — Stabiliser le cerveau | En développement — modèle local et chargement intégré préparés | Valider le chemin de génération local après compilation finale ; améliorer stabilité, latence, récupération d'erreurs et diagnostic |
| P1 — Conversation | En développement — contexte, mémoire explicite, historique et « cc » | Réponses longues cohérentes, résumé roulant, tests de régression, recherche sémantique et récupération après interruption |
| P2 — Voix fiable | En développement — reconnaissance Android et TTS avec callbacks de plage | Interruption complète, états visibles, synchronisation effective sur moteurs TTS variés et options vocales |
| P3 — Actions sûres | En développement avancé — apps, composeur, SMS brouillon, alarmes exactes et journal | Gestion/annulation de réveils, cas limites, retours d'exécution et permissions refusées |
| P4 — Recherche et mémoire | En développement — deux sources publiques, liens, dates disponibles, export mémoire | Sources institutionnelles/officielles, robustesse réseau, RAG sémantique, export fichier et suppression vérifiable |
| P5 — Sept modules | SECRETARY dispose de tâches et rappels Android ; DOCUMENTS importe/exporte du DOCX textuel et crée des PDF | Ajouter l'analyse vocale des dates, l'extraction PDF, la mise en forme DOCX avancée, puis construire BUSINESS, AGENT, RESEARCH et DEVELOPER |
| P6 — Design final | En développement — surface claire, orb, terminal et réglages | Finition Liquid Glass, animations adaptatives, accessibilité et navigation de l'historique |
| P7 — Pré-lancement | Préparatifs de packaging documentés | Audit sécurité/coûts, signature release, politique de confidentialité, sauvegarde/support et publication |

## Plan directeur — 10 grandes étapes, ordre de construction

1. **Cœur conversationnel local** — limiter proprement le contexte 2K, continuité multi-tours, stabilité des réponses, erreurs et conversation longue. <text color="success" weight="semibold">En cours</text>
2. **Compréhension et planification** — langage naturel plus robuste, intentions, clarification et planification des actions, sans annoncer de fonctions inexistantes.
3. **Voix** — états micro, transcription, TTS, interruption, synchronisation et réglages.
4. **Actions Android** — exécution vérifiée, confirmations, permissions, gestion des alarmes, résultats et journal.
5. **Recherche et mémoire** — sources fiables, robustesse réseau, citations/liens, recherche mémoire et suppression/export.
6. **DOCUMENTS** — extraction PDF, amélioration DOCX, modèles et formats.
7. **BUSINESS** — outils utiles du module, workflows, résultats vérifiables.
8. **AGENT et DEVELOPER** — missions multi-étapes, fichiers/code, confirmations et reprise.
9. **Interface finale** — design perle/liquid glass, navigation, animations, accessibilité, diagnostics.
10. **Pré-lancement** — intégration complète, audit confidentialité/coûts, packaging, signature, documentation et préparation de publication.

Nous avançons dans l'ordre. Une étape n'est déclarée terminée que lorsque ses changements sont intégrés et les critères d'acceptation vérifiables sont documentés. Les compilations et tests de validation finale seront réservés à la phase de pré-lancement, sauf besoin technique précis.

## Limites connues

- Qwen 1.5B quantifié est un cerveau local compact, pas un équivalent de ChatGPT dans le cloud.
- Le modèle sera intégré au paquet final puis copié dans le stockage privé ; prévoir l'espace pour l'APK et sa copie. Le nouveau workflow de packaging n'a pas encore été exécuté.
- La latence, la qualité en français, la RAM, la chauffe et la batterie ne sont pas mesurées.
- La disponibilité réelle du flux Bing RSS n'est pas confirmée ; Wikipédia reste la source de repli.
- Le mode distant et l'erreur historique `invalid_client_id` ne sont pas certifiés corrigés.
- Les sept modules ne sont pas encore construits. Les raccourcis Terminal ne remplacent pas leurs outils.
- Les comportements Android dépendent des permissions, du fabricant et des services installés ; leur statut reste « en développement » tant qu'ils ne sont pas vérifiés.

## Discipline de livraison

Aucun APK ni compilation ne sera lancé pendant cette phase de construction. Les workflows Android et émulateur sont passés en déclenchement manuel uniquement. Ils ne doivent pas être lancés avant que l'intégration de la vision finale soit terminée. Les pourcentages mesurent le travail de code intégré et ne transforment jamais un test non exécuté en résultat positif.

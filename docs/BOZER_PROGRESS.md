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

### Étape 1 — continuité et fiabilité du cœur conversationnel (29 novembre)
- Le prompt local est borné : les huit derniers messages valides (rôles user/assistant), budget de 2 200 caractères et limite de 500 caractères par message.
- Le contexte ancien conserve le premier objectif utilisateur, puis les deux extraits anciens les plus récents, avec trois extraits maximum de 100 caractères chacun.
- Les rôles non conversationnels sont filtrés avant de calculer le résumé ; les marqueurs ChatML injectés dans les messages, souvenirs et sources sont neutralisés.
- EYE_SEARCH transmet au modèle au maximum deux résultats, avec limites par titre (100), URL (120), extrait (140), source (80) et date (40) ; les souvenirs sont limités à quatre faits de 160 caractères maximum et les liens visibles sont également bornés.
- Une sortie vide du moteur ne devient plus une réponse assistant vide : BOZER renvoie un message de récupération explicite.
- Les souvenirs restent sélectionnés par pertinence ; le contexte récent est prioritaire.
- Tests de régression ajoutés pour le résumé roulant, le filtrage des rôles internes, l'injection ChatML, les sorties vides, le budget du prompt et la conservation de la dernière demande. Ils n'ont pas été exécutés.
- Commits clés : c3749b4, abbc868, e7ddc49, f1229c2, a9a93fc, a1860bc, a654fb3, c6fb775, b10e70d et 7fbc181.
- **État : code intégré ; compilation et validation sur appareil restent différées à la phase de validation finale.**

### Étape 2 — compréhension et planification des demandes (29 novembre)
- Le flux réel de conversation dans BozerExperience passe par BozerOrchestrator : classification, création du plan, puis réponse ; les actions Android sont envoyées au dialogue de confirmation au lieu d'être exécutées directement.
- Intentions prises en charge : conversation, recherche explicite, traduction, tâches SECRETARY (ajout, renommage, fin, liste) et actions Android déjà implémentées.
- Le planificateur décrit les vérifications et les preuves attendues ; une étape planifiée n'est jamais considérée comme réussie avant le résultat réel. Les rappels datés ont leur propre plan avec permissions Android, programmation AlarmManager et relecture SQLite.
- Une demande vide reçoit une clarification. Une échéance de rappel invalide ou déjà passée reçoit une clarification et ne crée aucune tâche.
- Le chemin de sauvegarde refuse également les échéances passées et les titres de tâche hors limites avant d'écrire en SQLite.
- La fin d'une tâche peut utiliser son numéro (y compris « numéro 2 ») dans l'ordre réellement affiché ; une tâche déjà terminée n'entraîne pas la sélection d'une autre tâche. Les correspondances textuelles ambiguës continuent de demander une précision. Le classificateur accepte aussi « traduis-moi … en anglais » et la ponctuation finale.
- Tests de régression ajoutés pour les heures invalides, le numéro de tâche, la stabilité de l'ordre affiché et l'étape de confirmation d'une action Android. Ils n'ont pas été exécutés.
- Commits clés : 7782a19, df8d080, 0b8f73e, 58ff40b, 77d4157, 16b04b8, 7908d71, 3a3a929, d69f450, 02e4860, 25d88ac et 794533d.
- **État : code intégré ; compilation et validation sur appareil restent différées à la phase de validation finale.**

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

### Étape 3 — voix locale BOZER (29 novembre)
- La sortie vocale sélectionne uniquement une voix française installée dont l'API Android indique qu'elle ne nécessite pas de connexion réseau ; aucune voix réseau n'est acceptée en repli.
- Le profil de signature BOZER privilégie les noms de voix masculins lorsque le moteur les expose, puis règle un débit posé (0,96) et un registre plus grave si le genre de la voix n'est pas identifiable. Android ne fournit pas de champ de genre normalisé : une voix non étiquetée n'est donc pas présentée comme un homme confirmé.
- Le surlignage mot/plage reste relié aux callbacks TTS ; les requêtes sont identifiées et interrompables. Les états de disponibilité et d'erreur sont renvoyés à l'interface.
- Ajout d'un aperçu vocal dans les réglages et d'un état lisible indiquant si une voix française hors ligne est présente.
- La dictée ne lance plus l'activité de reconnaissance Android générale. Sur Android 12+ (API 31), BOZER utilise exclusivement `SpeechRecognizer.createOnDeviceSpeechRecognizer` ; si le moteur local manque ou ne possède pas le pack français, aucune dictée réseau n'est tentée et un message l'explique.
- Android 8 à Android 11 ne disposent pas du chemin natif on-device utilisé ici : la dictée hors ligne est indiquée comme indisponible plutôt que de basculer vers un service externe.
- **Limite non masquée :** le timbre vocal neural propriétaire BOZER n'est pas encore embarqué dans l'APK. Le profil vocal utilise la voix locale installée sur l'appareil ; sa fluidité et son caractère masculin effectif dépendent des voix disponibles sur le téléphone. Une voix française non étiquetée est seulement abaissée légèrement, pas certifiée masculine.
- Aucun build, test automatisé ni test sur téléphone n'a été lancé pendant cette modification.
- **État : code vocal local et protections hors ligne intégrés ; validation de la qualité audio sur l'appareil réservée à la validation finale.**

### Voix
- Synthèse française locale uniquement : voix sélectionnée parmi les voix Android installées qui ne réclament pas de réseau, avec profil de débit/pitch BOZER et synchronisation du surlignage.
- Dictée uniquement avec le moteur Android on-device à partir d'Android 12 ; pas de repli vers une reconnaissance distante.
- Aucun mot de réveil permanent ni micro toujours ouvert. Le microphone est sollicité uniquement lors d'une dictée demandée.
- La voix neurale propriétaire BOZER, fournie avec son propre timbre dans l'APK, reste à produire ; le profil actuel ne remplace pas ce travail.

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
| P1 — Conversation | Code de contexte intégré — résumé roulant borné, mémoire explicite, historique, filtrage de rôles et récupération de sortie vide | Compiler et exécuter les régressions en validation finale ; recherche sémantique et reprise après interruption restent à construire |
| P2 — Voix fiable | Profil BOZER TTS local + reconnaissance on-device Android 12+ intégrés | Valider le timbre masculin réel, la fluidité et les packs fr-FR sur appareils cibles ; embarquer ultérieurement une vraie voix neurale BOZER |
| P3 — Actions sûres | En développement avancé — apps, composeur, SMS brouillon, alarmes exactes et journal | Gestion/annulation de réveils, cas limites, retours d'exécution et permissions refusées |
| P4 — Recherche et mémoire | En développement — deux sources publiques, liens, dates disponibles, export mémoire | Sources institutionnelles/officielles, robustesse réseau, RAG sémantique, export fichier et suppression vérifiable |
| P5 — Sept modules | SECRETARY dispose de tâches et rappels Android ; DOCUMENTS importe/exporte du DOCX textuel et crée des PDF | Ajouter l'analyse vocale des dates, l'extraction PDF, la mise en forme DOCX avancée, puis construire BUSINESS, AGENT, RESEARCH et DEVELOPER |
| P6 — Design final | En développement — surface claire, orb, terminal et réglages | Finition Liquid Glass, animations adaptatives, accessibilité et navigation de l'historique |
| P7 — Pré-lancement | Préparatifs de packaging documentés | Audit sécurité/coûts, signature release, politique de confidentialité, sauvegarde/support et publication |

## Plan directeur — 10 grandes étapes, ordre de construction

1. **Cœur conversationnel local** — contexte borné, objectif initial conservé, filtrage des rôles, protection ChatML et récupération des sorties vides. <text color="success" weight="semibold">Code intégré — validation finale différée</text>
2. **Compréhension et planification** — intentions raccordées au chat, plans vérifiables, clarification des rappels invalides, sélection sûre des tâches et confirmation des actions. <text color="success" weight="semibold">Code intégré — validation finale différée</text>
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

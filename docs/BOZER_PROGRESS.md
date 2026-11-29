# BOZER AI — Journal d'avancement

Dernière mise à jour : 29 novembre 2026
Branche de construction : `bozer-final-construction`

## Avancement global

**88 % de l'implémentation estimée du produit final.**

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

### Étape 4 — actions Android de base (29 novembre)
- Relecture du moteur existant : le classificateur relie les formulations explicites aux actions de téléphone, et le chat place l'action en attente dans une confirmation Compose avant exécution.
- Actions intégrées : ouverture d'applications installées par leur nom (correspondance exacte puis partielle), programmation de réveils, ouverture du composeur téléphonique avec numéro et préparation de SMS dans l'application SMS.
- La confirmation est obligatoire dans le flux de chat ; refus/annulation journalise le refus sans lancer l'action.
- Le composeur téléphonique ne passe pas d'appel automatiquement ; les SMS restent un brouillon à vérifier et envoyer par l'utilisateur. Les réveils passent par le planificateur Android et gèrent les autorisations d'alarmes exactes/notifications. Les résultats et échecs sont présentés et consignés sans stocker les numéros ni le contenu SMS dans le journal.
- **État : intégration du périmètre de base terminée provisoirement.** Compilation, tests et vérification sur téléphone restent non exécutés. Les commandes naturelles étendues, actions supplémentaires (réglages système, Bluetooth, Wi-Fi, etc.) et robustesse face aux variations des fabricants restent hors de ce périmètre de base.

### Étape 3 — voix neurale locale BOZER (29 novembre)
- Remplacement de la synthèse Android générique par **Supertonic 3 int8 via Sherpa-ONNX v2.0.3**, exécuté sur CPU local ; le code vocal ne comporte aucun client HTTP, API vocale ou modèle distant.
- Le profil vocal choisi est le preset masculin **M2 (speaker ID 6)**, en français (`lang=fr`), avec deux threads CPU, six étapes de génération et un débit initial de 0,96.
- Les sept fichiers ONNX/bin/JSON du modèle sont téléchargés par `scripts/prepare_bundled_model.sh` depuis une révision Hugging Face épinglée, puis packagés sous `app/src/main/assets/bozer-voice`. Le script ajoute les sommes SHA-256 locales et conserve la licence du modèle et la notice Apache-2.0 du moteur.
- La synthèse alimente un `AudioTrack` Android par blocs PCM ; les textes longs sont segmentés en phrases et le surlignage suit les segments parlés. L'arrêt et le remplacement d'une réponse invalident la génération active et arrêtent la lecture en cours.
- La lecture neurale est désactivée tant que l'utilisateur n'a pas accepté dans l'application les conditions de la licence OpenRAIL-M ; les conditions essentielles et le texte intégral livré dans le paquet sont consultables depuis les réglages.
- **Reconnaissance vocale distincte :** sur Android 12+ (API 31), BOZER utilise exclusivement `SpeechRecognizer.createOnDeviceSpeechRecognizer`. Si le moteur local ou le pack français manque, aucune dictée réseau n'est tentée. Les versions antérieures à Android 12 signalent l'indisponibilité de cette dictée locale native.
- **Limite produit assumée :** M2 est un modèle vocal masculin pré-entraîné, sélectionné comme signature BOZER ; ce n'est pas encore une voix créée ou entraînée exclusivement pour BOZER. Le modèle fait environ 145 Mo et augmente d'autant le poids des ressources du paquet avant compression.
- **Validation différée :** aucun téléchargement de modèle, build Android, test automatisé ni essai audio sur appareil n'a été exécuté pendant cette modification. Le débit réel et la fluidité dépendent du processeur et de la mémoire du téléphone et restent à mesurer sur appareil cible.
- **État : implémentation de la sortie neurale masculine hors ligne, de la dictée locale et de la gestion de licence intégrée au code ; validation audio finale réservée à la phase de validation du produit.**

### Voix
- Synthèse masculine neurale M2 via Sherpa-ONNX/Supertonic 3, fichier de modèle téléchargé et préparé pour les assets de l'APK par le script de packaging.
- Génération CPU locale avec flux PCM AudioTrack, interruption de lecture et surlignage synchronisé par phrase.
- Dictée uniquement avec le moteur Android on-device à partir d'Android 12 ; pas de repli vers une reconnaissance distante.
- Aucun mot de réveil permanent ni micro toujours ouvert. Le microphone est sollicité uniquement lors d'une dictée demandée.
- Le profil vocal est une voix masculine pré-entraînée M2 choisie comme signature BOZER, pas un timbre entraîné spécifiquement pour BOZER.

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

### Étape 9 — identité visuelle vivante (29 novembre)
- Nouveau langage visuel natif « Living Core » : atmosphère animée à halos et courbes fluides dessinés sur Canvas, plus un noyau optique BOZER avec rubans lumineux, anneaux en dégradé et respiration lente.
- L'animation du noyau est réutilisée dans l'accueil, les réponses BOZER et l'état de réflexion. La vitesse augmente légèrement pendant une réponse active.
- Accueil repensé avec une composition typographique forte, un espace central animé et une hiérarchie visuelle plus nette.
- Messages différenciés par matière, couleur et silhouette ; apparition douce avec fondu, translation et léger changement d'échelle.
- Barre supérieure avec transition animée entre accueil et conversation ; champ de saisie retravaillé avec reflet discret et commande d'envoi mise en évidence quand le texte est prêt.
- Transitions d'ouverture et de fermeture ajoutées aux panneaux Terminal, Documents, Business, Developer, Agent, historique, Secretary, réglages et mémoire.
- Les écrans Business, Documents, Developer, Agent, Secretary, Réglages et Historique partagent le fond animé ; leurs en-têtes réutilisent le noyau vivant et la palette vert profond, jade, ivoire et lavande. Le Terminal adopte un panneau dégradé assorti.
- Les boutons principaux ont des libellés accessibles pour les lecteurs d'écran ; les commandes tactiles principales conservent des cibles d'environ 40 à 44 dp.
- Les effets sont calculés localement avec Jetpack Compose Canvas/Animation : aucune vidéo distante, aucun service graphique payant et aucune image lourde ajoutée au paquet.
- **État : intégration du design et des transitions terminée dans le code.** Les contrôles visuels, la fluidité, la consommation et l'accessibilité doivent encore être vérifiés sur téléphones réels pendant la validation finale.


## État des phases du dossier maître

| Phase | État de code actuel | Travail restant majeur |
|---|---|---|
| P0 — Stabiliser le cerveau | En développement — modèle local et chargement intégré préparés | Valider le chemin de génération local après compilation finale ; améliorer stabilité, latence, récupération d'erreurs et diagnostic |
| P1 — Conversation | Code de contexte intégré — résumé roulant borné, mémoire explicite, historique, filtrage de rôles et récupération de sortie vide | Compiler et exécuter les régressions en validation finale ; recherche sémantique et reprise après interruption restent à construire |
| P2 — Voix fiable | Synthèse neurale masculine M2 hors ligne, reconnaissance on-device Android 12+, interruption et gate de licence intégrés | Validation audio réelle, qualité du français, latence, RAM et fluidité sur appareils cibles ; développer ultérieurement un timbre exclusif BOZER |
| P3 — Actions sûres | En développement avancé — apps, composeur, SMS brouillon, alarmes exactes et journal | Gestion/annulation de réveils, cas limites, retours d'exécution et permissions refusées |
| P4 — Recherche et mémoire | En développement — deux sources publiques, liens, dates disponibles, export mémoire | Sources institutionnelles/officielles, robustesse réseau, RAG sémantique, export fichier et suppression vérifiable |
| P5 — Modules métier | SECRETARY, DOCUMENTS, BUSINESS et le noyau AGENT/DEVELOPER sont intégrés au code | Validation finale ; OCR PDF scanné, mise en forme DOCX avancée et futurs outils RESEARCH |
| P6 — Design final | Identité Living Core, arrière-plan animé, noyau optique, messages et transitions intégrés | Validation visuelle, fluidité sur appareils modestes, réglage des animations et vérification d'accessibilité |
| P7 — Pré-lancement | Préparatifs de packaging documentés | Audit sécurité/coûts, signature release, politique de confidentialité, sauvegarde/support et publication |

## Plan directeur — 11 grandes étapes, ordre de construction

1. **Cœur conversationnel local** — contexte borné, objectif initial conservé, filtrage des rôles, protection ChatML et récupération des sorties vides. <text color="success" weight="semibold">Code intégré — validation finale différée</text>
2. **Compréhension et planification** — intentions raccordées au chat, plans vérifiables, clarification des rappels invalides, sélection sûre des tâches et confirmation des actions. <text color="success" weight="semibold">Code intégré — validation finale différée</text>
3. **Voix** — synthèse neurale masculine hors ligne, dictée locale, interruption, synchronisation, conditions de licence et réglages. <text color="success" weight="semibold">Code intégré — validation audio finale différée</text>
4. **Actions Android** — exécution vérifiée, confirmations, permissions, gestion des alarmes, résultats et journal.
5. **Recherche et mémoire** — sources fiables, robustesse réseau, citations/liens, recherche mémoire et suppression/export.
6. **DOCUMENTS** — extraction PDF, amélioration DOCX, modèles et formats.
7. **BUSINESS** — suivi local des recettes/dépenses, bilans et reçus PDF. Code intégré — validation finale différée.
8. **AGENT et DEVELOPER** — missions persistantes multi-étapes, outils contrôlés, création/vérification de fichiers, plugins déclaratifs, confirmations et reprise. Code intégré ; validation finale différée.
9. **Interface finale** — identité Living Core, composition d'accueil, noyau animé, surfaces cohérentes, transitions et libellés accessibles. Code intégré ; validation visuelle différée.
10. **MODE RÉALITÉ** — missions créées depuis un objectif, plan local persistant, outils autorisés, approbation avant écriture, livrable et vérification. V1 intégrée ; orchestration multi-modules et validation restent à compléter.
11. **Pré-lancement** — intégration complète, audit confidentialité/coûts, packaging, signature, documentation et préparation de publication.

Nous avançons dans l'ordre. Une étape n'est déclarée terminée que lorsque ses changements sont intégrés et les critères d'acceptation vérifiables sont documentés. Les compilations et tests de validation finale seront réservés à la phase de pré-lancement, sauf besoin technique précis.

## Limites connues

- Qwen 1.5B quantifié est un cerveau local compact, pas un équivalent de ChatGPT dans le cloud.
- Le modèle sera intégré au paquet final puis copié dans le stockage privé ; prévoir l'espace pour l'APK et sa copie. Le nouveau workflow de packaging n'a pas encore été exécuté.
- La latence, la qualité en français, la RAM, la chauffe et la batterie ne sont pas mesurées.
- La disponibilité réelle du flux Bing RSS n'est pas confirmée ; Wikipédia reste la source de repli.
- Le mode distant et l'erreur historique `invalid_client_id` ne sont pas certifiés corrigés.
- Les outils dédiés SECRETARY, DOCUMENTS, BUSINESS, AGENT et DEVELOPER sont intégrés au code ; RESEARCH reste à construire. AGENT est volontairement limité aux outils déclarés et aux missions prises en charge.
- Les comportements Android dépendent des permissions, du fabricant et des services installés ; leur statut reste « en développement » tant qu'ils ne sont pas vérifiés.

## Discipline de livraison

Aucun APK ni compilation ne sera lancé pendant cette phase de construction. Les workflows Android et émulateur sont passés en déclenchement manuel uniquement. Ils ne doivent pas être lancés avant que l'intégration de la vision finale soit terminée. Les pourcentages mesurent le travail de code intégré et ne transforment jamais un test non exécuté en résultat positif.

### Étape 5 — EYE_SEARCH et mémoire locale (29 novembre)
- Recherche publique Android intégrée sans clé API : Bing RSS et Wikipédia français, sources indépendantes avec tolérance à l'échec, URLs HTTP(S) filtrées, résultats dédoublonnés et limites de taille réseau.
- Recherche explicite en français routée par le cerveau ; en mode Hors ligne, ou sans connexion, BOZER indique qu'aucune recherche n'a été réalisée. Les résultats réellement reçus sont présentés comme données non fiables, bornés dans le prompt et accompagnés des sources.
- Mémoire explicite SQLite : sauvegarde uniquement à partir d'une demande formulée (ex. « mémorise »), sélection de faits pertinents pour le contexte, modification/suppression, effacement et export JSON exposés par le dépôt/UI.
- Les faits mémorisés sont séparés de l'historique conversationnel et limités dans le contexte du modèle ; le contenu des sources et souvenirs est neutralisé contre les marqueurs ChatML.
- **État : fonctionnalités déjà présentes dans le code et inspectées ; cette étape ne nécessite pas de réécriture. Compilation, essais réseau et validation sur appareil restent non exécutés.**

### Étape 6 — DOCUMENTS (fonctionnalités de base intégrées, 29 novembre)
- Vérification du code `BozerDocuments.kt` : création PDF multipage, export DOCX Open XML, import de texte depuis DOCX standard, édition du contenu dans l'écran Android, choix de destination via Storage Access Framework.
- Le registre des capacités de `BozerBrain` a été ajusté : documents de base sont disponibles, avec une description de leur portée (pas un traitement documentaire complet).
- Limites initiales : styles avancés, tableaux et images DOCX ne sont pas conservés. L'extraction de texte PDF a été intégrée dans l'extension décrite ci-dessous ; aucun build/test/appareil n'a été exécuté.
- **État : étape 6 intégrée au code** pour l'import DOCX, l'extraction textuelle des PDF et la création PDF/DOCX. L'OCR des PDF scannés et la mise en page Word avancée restent hors périmètre.


### Étape 6 — DOCUMENTS : extraction PDF ajoutée (29 novembre 2026)
- Ajout de PDFBox Android pour extraire localement le texte des PDF, sans envoi à un service externe.
- Import depuis le sélecteur Android des PDF et DOCX dans le même écran DOCUMENTS, édition du texte extrait et export PDF/DOCX.
- Limites de traitement PDF : 20 Mo, 200 pages et 40 000 caractères ; les PDF scannés/image sans couche textuelle ne sont pas OCR et sont signalés.
- L'import Word textuel existant est conservé. Styles, tableaux et images Word ne sont pas garantis.
- Intégration code et commits : dépendance PDFBox `3a75443`, import PDF `57ab789`, registre de capacité `faf8b05`.
- Aucun build, test automatisé ou essai sur appareil n'a été exécuté. Cette fonctionnalité est intégrée au code mais reste à valider lors de l'étape de validation finale.

### Étape 7 — BUSINESS (29 novembre 2026)
- Création d'un vrai espace BUSINESS accessible depuis le Terminal BOZER ; le raccourci ouvre le module au lieu de préparer une phrase générique.
- Registre local de recettes et dépenses dans une base SQLite séparée de la base de conversations, avec libellé, client/fournisseur facultatif, montant entier en FCFA, moyen de paiement indiqué et horodatage.
- Tableau de bord avec recettes, dépenses et solde net de la journée, ainsi qu'un récapitulatif du mois en cours.
- Historique filtrable (tout, recettes, dépenses), suppression après confirmation et validation des libellés/montants positifs.
- Génération locale d'un reçu PDF pour une recette et export CSV du registre (jusqu'à 10 000 opérations) via le sélecteur de fichiers Android.
- Le moyen de paiement est uniquement une indication de suivi : aucune collecte, initiation ou réception de paiement, intégration CinetPay/Orange Money ni facturation fiscale certifiée n'est simulée.
- Tests instrumentés ajoutés pour le calcul recettes/dépenses/solde, la persistance, le refus des entrées invalides et la suppression ; ils n'ont pas été exécutés.
- Commits de l'étape : module fc9a678, raccourci Terminal 18c33ec, navigation 76804c6, registre d041c1e, tests 520d36a, ajustement du formulaire dd67b99.
- **État : périmètre BUSINESS de suivi d'activité intégré au code ; compilation, tests et validation sur téléphone restent différés à la validation finale.**


### Étape 8 — DEVELOPER et AGENT contrôlé (29 novembre 2026)

**État : étape 8 intégrée au code dans le périmètre défini.** L'atelier DEVELOPER est relié à un moteur de missions multi-étapes persistant et à un premier moteur de plugins utilisables dans la conversation BOZER.

- **Moteur de missions :** nouvelle base SQLite locale nommée bozer_agent.db, séparée de l'historique du chat. Chaque mission et chaque étape possèdent un état, un ordre, un résultat et une horodatation. États mission : prête, en cours, en attente de confirmation, en pause, terminée, échouée ou annulée.
- **Exécution contrôlée :** registre d'outils natifs autorisés. Le moteur exécute les étapes de validation automatiquement, s'arrête avant une écriture sensible, puis ne reprend qu'après une confirmation explicite. La confirmation n'autorise qu'une seule étape.
- **Reprise :** si le processus Android s'arrête pendant une étape, le prochain lancement réinitialise l'étape interrompue en attente et place la mission en pause. Les opérations de création sont idempotentes : un fichier déjà présent avec le même contenu peut être vérifié sans duplication ; un contenu différent n'est jamais écrasé.
- **Espace de projet privé :** création de fichiers texte/code dans le dossier privé de l'application bozer-workspace, taille limitée à 1 Mo, chemins absolus et traversées de dossiers refusés. Après création, BOZER relit le fichier et compare son empreinte SHA-256. L'écran AGENT permet de parcourir les fichiers générés, d'en afficher un aperçu et de les exporter par le sélecteur Android.
- **Plugins déclaratifs :** manifeste versionné (schéma 1), identifiant, nom, version, description, déclencheurs et réponse. Le seul adaptateur exécutable activé dans cette première version est template_reply : il répond à une phrase exacte et est branché au chat principal. Les plugins sont stockés dans le répertoire privé de l'application.
- **Permissions et sécurité :** l'installation d'un fichier ou d'un plugin nécessite l'accord de l'utilisateur. Aucun script arbitraire, commande shell, exécution de code importé, appel réseau de plugin ou permission Android n'est accordé aux plugins.
- **Interface :** nouveau raccourci « Automatiser » dans le Terminal, écran AGENT avec création de missions fichier/plugin, journal des étapes, approbation ponctuelle, annulation, reprise/réessai, aperçu des fichiers et test des plugins installés. DEVELOPER conserve l'édition/import/export manuels.
- **Intégration conversationnelle :** BOZER teste les déclencheurs exacts (insensibles à la casse et à la ponctuation finale) des plugins installés avant de passer au dialogue général ; une réponse de plugin passe ensuite par le flux habituel d'affichage et de voix.
- **Tests instrumentés ajoutés :** barrière de confirmation avant écriture, création et vérification SHA-256, installation d'un plugin et correspondance exacte du déclencheur (casse/ponctuation), récupération après interruption, rejet des chemins sortants et absence d'écrasement d'un fichier différent. Ils sont présents dans BozerAgentInstrumentedTest.kt mais **n'ont pas été exécutés**.
- Commits principaux : moteur 95f1150, écran AGENT 233297f, routage Terminal 2bdac79, registre c3e911b, branchement chat/plugins 6d41a58, atelier DEVELOPER 6d4af24, durcissement 8e036c3, tests b7fc723, normalisation des déclencheurs d8cadee, couverture de la ponctuation e1f8a3a, fermeture de la base au cycle de vie 022fb97, annulation des missions 5fd9c02, tests de confinement et non-écrasement 8696d7a.
- **Limites restantes et assumées :** l'agent ne transforme pas encore toute demande libre en programme d'action arbitraire. Il prend en charge les missions fichier et installation de plugin déclaratif ci-dessus. Il ne lance pas de scripts, ne construit pas encore automatiquement des APK et ne travaille pas en arrière-plan invisible toute la nuit. Les missions restent locales et reprenables depuis l'application.
- **Validation :** code et navigation intégrés à la branche ; aucun build, test automatisé ni essai sur téléphone n'a été lancé. La compilation et la validation réelle restent à la phase finale du projet.



### Étape 10 — MODE RÉALITÉ : première version intégrée (29 novembre 2026)
- **Entrée par objectif :** le classificateur BOZER reconnaît les demandes explicites de type « Mode Réalité », « prépare », « organise », « construis », « lance » ou « planifie » lorsqu'elles décrivent un objectif suffisamment détaillé. Les commandes téléphoniques, rappels, tâches et recherches explicites conservent la priorité de leur routage dédié.
- **Mission persistante :** un objectif valide crée une mission `REALITY_GOAL` dans la base SQLite de l'agent avec quatre étapes ordonnées et un état par étape.
- **Plan local :** le chat demande au cerveau local BOZER (mode Automatique ou Hors ligne) de produire 5 à 7 étapes adaptées à l'objectif lorsque le modèle est chargé. Le résultat est conservé comme proposition, jamais comme preuve d'exécution ni comme commande d'outil. En mode En ligne, aucun appel distant n'est lancé pour préserver l'accès gratuit. Si le cerveau local n'est pas prêt ou ne renvoie pas de plan exploitable, le moteur utilise un plan de secours déterministe par catégorie de projet.
- **Outils déclarés :** validation de l'objectif, validation du chemin/contenu, création d'un fichier privé et relecture avec comparaison SHA-256. L'exécution passe par le registre fermé d'outils du moteur existant.
- **Confirmation ponctuelle :** le moteur s'arrête avant la création du fichier. Il n'écrit rien tant que l'utilisateur n'a pas approuvé cette étape dans AGENT. La reprise appelle uniquement l'étape approuvée.
- **Intégration UX :** une demande Mode Réalité depuis la conversation crée la mission puis ouvre l'écran AGENT ; l'écran AGENT propose aussi un champ de création par objectif et affiche le journal, les étapes et leur statut.
- **Gratuité :** aucune vérification d'abonnement ni aucun verrou payant n'est ajouté à ce parcours. La préparation du plan et les opérations locales de cette V1 ne nécessitent pas d'API payante ni de réseau.
- **Tests ajoutés, non exécutés :** couverture instrumentée du plan de mission, de l'arrêt avant approbation, de l'absence d'écriture anticipée, de la création après accord, de la relecture SHA-256 et du rejet d'un objectif trop court.
- **Limites de V1 :** le plan peut venir du cerveau local ou du secours heuristique ; il ne lance pas de recherche web depuis le moteur de mission. L'étape multi-outils n'enchaîne pas encore automatiquement RESEARCH, DOCUMENTS, BUSINESS ou les actions Android. Elle ne lance pas de scripts/code arbitraires et ne fonctionne pas en arrière-plan invisible. Le livrable actuellement exécuté est un plan local vérifiable, pas la réalisation complète de tout objectif formulé.
- **État :** première version intégrée dans le chat, le moteur AGENT et le journal des missions. L'orchestration multi-modules, la planification plus adaptative et la validation finale restent à réaliser. Aucun build, test automatisé ou essai sur téléphone n'a été lancé.

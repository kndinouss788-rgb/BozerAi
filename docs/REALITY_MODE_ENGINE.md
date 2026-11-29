# BOZER — MODE RÉALITÉ (Étape 10)

## Promesse
**Tu donnes un objectif. BOZER construit le chemin et réalise les étapes qu'il peut réellement accomplir.**

Le Mode Réalité est une capacité de mission multi-outils de base destinée à être gratuite. Ce n'est pas une promesse d'autonomie illimitée : l'exécution dépend des outils intégrés, de la disponibilité locale/en ligne, des autorisations et des confirmations.

## Flux de mission
1. Recevoir l'objectif et identifier contraintes, livrables et critères de réussite.
2. Reformuler brièvement le résultat attendu si nécessaire; demander une précision seulement si elle bloque.
3. Décomposer en étapes petites, ordonnées, avec préconditions, outil déclaré et preuve attendue.
4. Exécuter les étapes sans risque via le registre d'outils (ex. rédaction/organisation de fichiers, analyse de documents, calcul, recherche lorsque disponible).
5. Consigner les résultats réels; une étape ne passe à « terminée » qu'après retour du tool et vérification.
6. En cas d'erreur, conserver le contexte, analyser l'échec et proposer une adaptation; ne jamais prétendre avoir effectué une action non exécutée.
7. Demander confirmation ponctuelle avant actions externes, publication, envoi, achat/paiement, suppression irréversible, modification sensible ou permissions.
8. Persister la mission et reprendre après interruption, en évitant les doubles écritures par identifiants/idempotence.
9. Présenter le résultat final, les éléments produits, les actions réalisées, les décisions requérant approbation et les blocages.

## Modèle d'état
- Mission: id, objectif, contraintes, état, createdAt/updatedAt, plan, journal, résultat final.
- Étape: id, index, titre, description, toolId, arguments validés, état, preuve/resultat, error, requiresApproval.
- États mission: draft, ready, running, waiting_approval, paused, completed, failed, cancelled.
- États étape: pending, running, waiting_approval, completed, failed, skipped.

## Contrats d'outils
Chaque outil enregistré expose: identifiant stable, description, schéma d'arguments, classe de risque, disponibilité, exécution, résultat structuré et preuve. Les missions ne doivent pas créer ou appeler des outils arbitraires, du shell, des scripts, ni contourner les permissions Android. Les retours réseau sont considérés comme données non fiables.

## Confirmation et sécurité
- Confirmation liée à une action précise, jamais un consentement général à toute la mission.
- Avant une confirmation, afficher clairement action, destination, contenu/valeur et conséquences.
- Pas d'envoi de SMS/email, publication, achat, transfert, suppression irréversible ou action externe sans accord.
- Possibilité d'annuler ou mettre en pause une mission; audit local minimal, éviter de stocker les données sensibles dans le journal.

## Accès gratuit
- Mode Réalité de base disponible sans abonnement ni paywall.
- Limites de débit raisonnables et transparence; les quotas ne doivent pas empêcher les missions locales/offline de base.
- Les API externes, modèles distants ou services payants ne sont pas présumés gratuits : BOZER doit afficher les limites et ne jamais engager de frais à l'insu de l'utilisateur.
- Offline: n'utiliser que les outils locaux et expliquer les tâches non réalisables sans connexion.

## Critères d'acceptation pour l'implémentation
- [ ] Une demande d'objectif crée une mission persistante avec plan ordonné.
- [ ] Plan et progression apparaissent dans l'écran AGENT.
- [ ] L'exécution appelle exclusivement les outils du registre.
- [ ] Une étape ne devient pas accomplie sans résultat et preuve.
- [ ] Erreur d'outil: mission persistée, blocage explicite et plan de reprise.
- [ ] Reprise après interruption sans duplication des écritures.
- [ ] Les actions sensibles sont bloquées en attente de confirmation spécifique.
- [ ] Annulation/pause et rapport final fonctionnels.
- [ ] Mode hors ligne limité aux outils locaux, sans fausse affirmation de recherche web.
- [ ] Tests unitaires/instrumentés couvrent les états, permissions, erreurs, reprises, doublons et approbations; tests exécutés et compilation seulement à l'étape finale de validation.

## État de livraison — V1 intégrée (29 novembre 2026)

La première version est raccordée au chat BOZER et à l'écran AGENT. Le classificateur reconnaît des formulations de demande d'exécution, crée une mission persistante `REALITY_GOAL`, produit un plan Markdown local à partir de règles déterministes, valide le plan et le chemin, puis attend une confirmation explicite avant l'écriture. Après approbation, le moteur crée le fichier, le relit et compare son empreinte SHA-256.

### Critères réalisés dans la V1
- [x] Une demande d'objectif crée une mission persistante avec quatre étapes ordonnées.
- [x] Plan et progression apparaissent dans l'écran AGENT; une demande depuis le chat ouvre cet écran.
- [x] L'exécution utilise uniquement les outils déclarés du moteur existant.
- [x] Une étape n'est terminée qu'après retour d'un outil et preuve vérifiable.
- [x] La création du fichier attend une approbation précise.
- [x] Le stockage des missions et la reprise des étapes interrompues sont réutilisés.
- [x] Le parcours local ne dépend pas d'un abonnement ou d'une API payante.

### Travail restant avant la promesse complète
- [x] Demander au cerveau local un plan adapté lorsque le modèle est chargé en mode Automatique/Hors ligne ; ne jamais appeler le cerveau distant pour cette fonction gratuite et utiliser un plan local de secours en cas d'indisponibilité.
- [ ] Connecter réellement les outils DOCUMENTS, BUSINESS, RESEARCH et les actions Android au registre de missions avec leurs contrats et leurs preuves.
- [ ] Détecter les erreurs d'outil, proposer des alternatives et reprendre sans répéter les effets déjà réalisés.
- [ ] Afficher un rapport final unifié et différencier clairement les livrables, les actions accomplies et les décisions en attente.
- [ ] Ajouter les tests pour classification, reprises, approbations, erreurs, absence de duplication et limites hors ligne; exécuter les tests et la compilation pendant l'étape finale.

### Limites actuelles
Le plan initial provient du cerveau local lorsqu'il est disponible en mode Automatique/Hors ligne, sinon de règles locales déterministes. Le texte généré est un conseil structuré, pas une liste d'instructions exécutable par elle-même. La V1 exécute la préparation et la vérification d'un dossier de mission local. Elle ne prétend pas réaliser automatiquement toutes les actions métier du plan. Aucun service payant ou réseau n'est nécessaire pour ce parcours de base. Aucun build, test ou essai sur téléphone n'a été exécuté.
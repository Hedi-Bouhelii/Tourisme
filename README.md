# Tourisme et patrimoine en Tunisie : web service RDF

Spring Boot 3 + Apache Jena. Le graphe `src/main/resources/tourisme.ttl` contient le
vocabulaire RDFS (préfixe `tn:`) et les données. Le service charge deux modèles :
brut et avec inférence RDFS (`ModelFactory.createRDFSModel`).

## Lancer
```bash
mvn spring-boot:run          # ou : mvn package && java -jar target/*.jar
```
Port : 8088.

## Endpoints (JSON)
| Endpoint | Exemple |
|---|---|
| Sites par type | /api/sites?type=Musee&inference=true |
| Sites UNESCO | /api/sites/unesco?avant=1990 |
| Note moyenne par lieu | /api/lieux/notes?minAvis=1 |
| Hébergements | /api/hebergements?prixMax=200&etoilesMin=3 |
| Guides par langue | /api/guides?langue=anglais |
| Lieux d'un gouvernorat | /api/gouvernorats/GouvTunis/lieux |
| Lieux fréquentés | /api/touristes/Emma/lieux?inference=false |
| Comparaison avec/sans inférence | /api/inference/comparaison |
| Triplets inférés | /api/inference/triplets |

Erreurs : 400 (paramètre invalide), 404 (ressource inconnue), au format `{"statut", "erreur"}`.

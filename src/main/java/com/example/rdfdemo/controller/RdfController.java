package com.example.rdfdemo.controller;

import com.example.rdfdemo.service.RdfService;
import com.example.rdfdemo.service.RdfService.Iri;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@RestController
@RequestMapping("/api")
public class RdfController {

    private static final Set<String> TYPES_SITES =
            Set.of("SiteTouristique", "SiteArcheologique", "SiteReligieux", "Musee", "Medina", "Plage");

    private final RdfService rdf;

    public RdfController(RdfService rdf) { this.rdf = rdf; }

    // 1. Sites touristiques, filtrables par type. Sans inférence, type=SiteTouristique renvoie 0 (R1 + R3).
    @GetMapping("/sites")
    public List<Map<String, Object>> sites(@RequestParam(defaultValue = "SiteTouristique") String type,
                                           @RequestParam(defaultValue = "true") boolean inference) {
        if (!TYPES_SITES.contains(type))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "type inconnu, valeurs possibles : " + TYPES_SITES);
        return rdf.select("""
            SELECT ?site ?nom ?ville ?unesco ?prix WHERE {
              ?site a ?type ; rdfs:label ?nom .
              OPTIONAL { ?site tn:seTrouveA/rdfs:label ?ville . FILTER(lang(?ville) = "fr") }
              OPTIONAL { ?site tn:inscritUnesco ?unesco }
              OPTIONAL { ?site tn:prixEntree ?prix }
            } ORDER BY ?nom""", inference, Map.of("type", Iri.tn(type)));
    }

    // 2. Sites UNESCO inscrits avant une année donnée (FILTER numérique + tri).
    @GetMapping("/sites/unesco")
    public List<Map<String, Object>> unesco(@RequestParam(defaultValue = "2100") int avant) {
        return rdf.select("""
            SELECT ?site ?nom ?annee WHERE {
              ?site rdfs:label ?nom ; tn:inscritUnesco ?annee .
              FILTER(YEAR(?annee) < ?avant)
            } ORDER BY ?annee ?nom""", false, Map.of("avant", avant));
    }

    // 3. Note moyenne par lieu (agrégats AVG, COUNT, GROUP BY, HAVING).
    @GetMapping("/lieux/notes")
    public List<Map<String, Object>> notes(@RequestParam(defaultValue = "1") int minAvis) {
        return rdf.select("""
            SELECT ?lieu ?nom (AVG(?n) AS ?moyenne) (COUNT(?avis) AS ?nbAvis) WHERE {
              ?avis tn:portesur ?lieu ; tn:note ?n .
              ?lieu rdfs:label ?nom .
            } GROUP BY ?lieu ?nom
              HAVING (COUNT(?avis) >= ?minAvis)
              ORDER BY DESC(?moyenne)""", false, Map.of("minAvis", minAvis));
    }

    // 4. Hébergements selon un prix maximal et un nombre d'étoiles minimal.
    @GetMapping("/hebergements")
    public List<Map<String, Object>> hebergements(@RequestParam(defaultValue = "100000") double prixMax,
                                                  @RequestParam(defaultValue = "0") int etoilesMin) {
        if (prixMax <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "prixMax doit être positif");
        return rdf.select("""
            SELECT ?h ?nom ?ville ?prix ?etoiles WHERE {
              ?h a tn:Hebergement ; rdfs:label ?nom ; tn:prixNuit ?prix ;
                 tn:seTrouveA/rdfs:label ?ville .
              FILTER(lang(?ville) = "fr")
              OPTIONAL { ?h tn:nombreEtoiles ?e }
              BIND(COALESCE(?e, 0) AS ?etoiles)
              FILTER(?prix <= ?prixMax && ?etoiles >= ?etoilesMin)
            } ORDER BY ?prix""", true, Map.of("prixMax", prixMax, "etoilesMin", etoilesMin));
    }

    // 5. Guides parlant une langue (regex insensible à la casse) et leurs circuits.
    @GetMapping("/guides")
    public List<Map<String, Object>> guides(@RequestParam(defaultValue = "") String langue) {
        return rdf.select("""
            SELECT ?guide ?nom (GROUP_CONCAT(DISTINCT ?l; separator=", ") AS ?langues) ?circuit WHERE {
              ?guide a tn:Guide ; foaf:name ?nom ; tn:langueParlee ?l .
              OPTIONAL { ?c tn:guidePar ?guide ; rdfs:label ?circuit }
              FILTER EXISTS { ?guide tn:langueParlee ?x . FILTER regex(?x, ?langue, "i") }
            } GROUP BY ?guide ?nom ?circuit ORDER BY ?nom""", true, Map.of("langue", langue));
    }

    // 6. Tous les lieux situés dans un gouvernorat (chemin de propriétés : site -> ville -> gouvernorat).
    @GetMapping("/gouvernorats/{id}/lieux")
    public List<Map<String, Object>> lieuxDuGouvernorat(@PathVariable String id) {
        if (!rdf.existe(id, "Gouvernorat"))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "gouvernorat inconnu : " + id);
        return rdf.select("""
            SELECT ?lieu ?nom ?type WHERE {
              ?lieu tn:seTrouveA/tn:dansGouvernorat ?g ; rdfs:label ?nom ; a ?type .
              FILTER(?type IN (tn:SiteArcheologique, tn:SiteReligieux, tn:Musee, tn:Medina,
                               tn:Plage, tn:Hotel, tn:MaisonDHotes))
            } ORDER BY ?type ?nom""", false, Map.of("g", Iri.tn(id)));
    }

    // 7. Lieux fréquentés par un touriste : vide sans inférence, complet avec (R2 : aVisite, aSejourneA -> aFrequente).
    @GetMapping("/touristes/{id}/lieux")
    public List<Map<String, Object>> frequentations(@PathVariable String id,
                                                    @RequestParam(defaultValue = "true") boolean inference) {
        if (!rdf.existe(id, "Touriste"))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "touriste inconnu : " + id);
        return rdf.select("""
            SELECT ?lieu ?nom WHERE {
              ?t tn:aFrequente ?lieu . ?lieu rdfs:label ?nom .
            } ORDER BY ?nom""", inference, Map.of("t", Iri.tn(id)));
    }

    // 8. Comparaison chiffrée avec / sans inférence pour la soutenance.
    @GetMapping("/inference/comparaison")
    public List<Map<String, Object>> comparaison() {
        Map<String, String> requetes = new LinkedHashMap<>();
        requetes.put("Sites touristiques (R1 + R3)", "?x a tn:SiteTouristique");
        requetes.put("Lieux (R1 + R3)", "?x a tn:Lieu");
        requetes.put("Personnes foaf:Person (R1)", "?x a foaf:Person");
        requetes.put("Guides (R5 sur tn:langueParlee)", "?x a tn:Guide");
        requetes.put("Avis (R5 sur tn:note)", "?x a tn:Avis");
        requetes.put("Fréquentations tn:aFrequente (R2)", "?x tn:aFrequente ?y");
        requetes.put("Localisations tn:situeDans (R2)", "?x tn:situeDans ?y");
        List<Map<String, Object>> out = new ArrayList<>();
        requetes.forEach((label, motif) -> {
            String q = "SELECT (COUNT(*) AS ?n) WHERE { " + motif + " }"; // motifs constants, pas d'entrée utilisateur
            Map<String, Object> ligne = new LinkedHashMap<>();
            ligne.put("requete", label);
            ligne.put("sansInference", rdf.select(q, false, Map.of()).get(0).get("n"));
            ligne.put("avecInference", rdf.select(q, true, Map.of()).get(0).get("n"));
            out.add(ligne);
        });
        return out;
    }

    // 9. Les triplets ajoutés par le raisonneur.
    @GetMapping("/inference/triplets")
    public List<Map<String, String>> triplets() { return rdf.triplesInferes(); }
}

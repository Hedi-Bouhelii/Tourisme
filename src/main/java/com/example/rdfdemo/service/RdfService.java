package com.example.rdfdemo.service;

import org.apache.jena.query.*;
import org.apache.jena.rdf.model.*;
import org.apache.jena.riot.RDFDataMgr;
import org.springframework.stereotype.Service;

import java.util.*;

/** Charge le graphe Turtle, prépare un modèle brut et un modèle avec inférence RDFS. */
@Service
public class RdfService {

    public static final String NS = "http://example.org/tourisme#";

    private static final String PREFIXES = """
        PREFIX tn:   <http://example.org/tourisme#>
        PREFIX rdf:  <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
        PREFIX rdfs: <http://www.w3.org/2000/01/rdf-schema#>
        PREFIX xsd:  <http://www.w3.org/2001/XMLSchema#>
        PREFIX foaf: <http://xmlns.com/foaf/0.1/>
        PREFIX geo:  <http://www.w3.org/2003/01/geo/wgs84_pos#>
        """;

    private final Model base;      // données telles qu'écrites dans le fichier
    private final InfModel infere; // mêmes données + règles RDFS (R1 à R6)

    public RdfService() {
        base = RDFDataMgr.loadModel("tourisme.ttl");
        infere = ModelFactory.createRDFSModel(base);
    }

    /**
     * Exécute un SELECT. Les paramètres sont injectés par ParameterizedSparqlString
     * (jamais par concaténation) : String/Integer/Double -> littéral, Iri -> URI.
     */
    public List<Map<String, Object>> select(String body, boolean inference, Map<String, Object> params) {
        ParameterizedSparqlString pss = new ParameterizedSparqlString(PREFIXES + body);
        params.forEach((k, v) -> {
            if (v instanceof Iri iri) pss.setIri(k, iri.uri());
            else if (v instanceof Integer i) pss.setLiteral(k, i);
            else if (v instanceof Double d) pss.setLiteral(k, d);
            else pss.setLiteral(k, String.valueOf(v));
        });
        List<Map<String, Object>> rows = new ArrayList<>();
        try (QueryExecution qe = QueryExecutionFactory.create(pss.asQuery(), inference ? infere : base)) {
            ResultSet rs = qe.execSelect();
            while (rs.hasNext()) {
                QuerySolution sol = rs.next();
                Map<String, Object> row = new LinkedHashMap<>();
                for (String v : rs.getResultVars()) {
                    RDFNode n = sol.get(v);
                    if (n == null) continue;                       // variable OPTIONAL non liée
                    if (n.isLiteral()) {
                        Object val = n.asLiteral().getValue();
                        row.put(v, val instanceof Number ? val : n.asLiteral().getLexicalForm());
                    } else if (n.isURIResource() && n.asResource().getURI().startsWith(NS)) {
                        row.put(v, n.asResource().getLocalName()); // id court, réutilisable dans les URL
                    } else {
                        row.put(v, n.toString());
                    }
                }
                rows.add(row);
            }
        }
        return rows;
    }

    /** Vrai si la ressource tn:id existe dans le graphe avec le type donné (inférence comprise). */
    public boolean existe(String id, String classe) {
        return infere.contains(infere.createResource(NS + id),
                org.apache.jena.vocabulary.RDF.type, infere.createResource(NS + classe));
    }

    /** Triplets que le raisonneur a ajoutés sur les ressources du domaine. */
    public List<Map<String, String>> triplesInferes() {
        List<Map<String, String>> out = new ArrayList<>();
        infere.difference(base).listStatements().forEachRemaining(s -> {
            if (s.getSubject().isAnon() || !s.getSubject().getURI().startsWith(NS)) return;
            if (s.getSubject().equals(s.getObject())) return;                 // A subClassOf A, etc.
            if (s.getObject().isURIResource()) {
                String o = s.getObject().asResource().getURI();
                if (o.startsWith("http://www.w3.org/")) return;                // rdfs:Resource, rdf:Property...
            }
            out.add(Map.of("sujet", s.getSubject().getLocalName(),
                           "predicat", s.getPredicate().getLocalName(),
                           "objet", s.getObject().isURIResource()
                                    ? s.getObject().asResource().getLocalName()
                                    : s.getObject().toString()));
        });
        out.sort(Comparator.comparing((Map<String, String> m) -> m.get("predicat")).thenComparing(m -> m.get("sujet")));
        return out;
    }

    public record Iri(String uri) {
        public static Iri tn(String localName) { return new Iri(NS + localName); }
    }
}

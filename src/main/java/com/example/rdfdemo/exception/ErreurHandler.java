package com.example.rdfdemo.exception;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/** Toutes les erreurs ressortent en JSON lisible : {"statut": 400, "erreur": "..."} */
@RestControllerAdvice
public class ErreurHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> statut(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode())
                .body(Map.of("statut", e.getStatusCode().value(), "erreur", String.valueOf(e.getReason())));
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<Map<String, Object>> parametre(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("statut", 400, "erreur", "paramètre invalide : " + e.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> autre(Exception e) {
        return ResponseEntity.internalServerError().body(Map.of("statut", 500, "erreur", e.getClass().getSimpleName()));
    }
}

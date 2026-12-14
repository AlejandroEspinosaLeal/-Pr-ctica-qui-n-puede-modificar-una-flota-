package es.daw2a.bshipalong.domain.exceptions;

public class ShipNotFoundException extends RuntimeException {
    public ShipNotFoundException(Long id) {
        super("Ship not found: " + id);
    }
}
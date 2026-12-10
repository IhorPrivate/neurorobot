package ua.nure.neurorobot.ai;

/** Guards against invalid models (specification: ModelValidator). */
public interface ModelValidator {

    /** @throws IllegalArgumentException when tensor shapes do not match the topology */
    void validateDimensions(ModelArchitecture architecture, ModelParameters parameters);

    /** @throws IllegalArgumentException when a value lies outside [-limit, limit] */
    void validateRanges(ModelParameters parameters, double limit);

    /** @throws IllegalArgumentException when a value is NaN or infinite */
    void validateFinite(ModelParameters parameters);

    /** Hex SHA-256 of the canonical byte form of the parameters (schema version, shapes, IEEE-754 bits, big-endian). */
    String computeHash(ModelParameters parameters);
}

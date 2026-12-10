package ua.nure.neurorobot.ai;


/**
 * Skeleton stand-in for {@link ModelValidator} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/02-ai-core} deletes this class in the commit that adds the real implementation.
 */
public class StubModelValidator implements ModelValidator {

    @Override
    public void validateDimensions(ModelArchitecture architecture, ModelParameters parameters) {
        throw new UnsupportedOperationException("ModelValidator.validateDimensions is not implemented yet (feature/02-ai-core)");
    }

    @Override
    public void validateRanges(ModelParameters parameters, double limit) {
        throw new UnsupportedOperationException("ModelValidator.validateRanges is not implemented yet (feature/02-ai-core)");
    }

    @Override
    public void validateFinite(ModelParameters parameters) {
        throw new UnsupportedOperationException("ModelValidator.validateFinite is not implemented yet (feature/02-ai-core)");
    }

    @Override
    public String computeHash(ModelParameters parameters) {
        throw new UnsupportedOperationException("ModelValidator.computeHash is not implemented yet (feature/02-ai-core)");
    }
}

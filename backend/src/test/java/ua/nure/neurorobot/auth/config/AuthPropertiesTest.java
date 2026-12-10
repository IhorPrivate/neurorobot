package ua.nure.neurorobot.auth.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.Test;

class AuthPropertiesTest {

    // red when: the upper bound of the admin password is above 72, the BCrypt limit
    @Test
    void U17_adminPassword_above72Characters_isRejectedByValidation() {
        try (ValidatorFactory factory = Validation.byDefaultProvider().configure()
                .messageInterpolator(new ParameterMessageInterpolator()).buildValidatorFactory()) {
            Validator validator = factory.getValidator();

            Set<ConstraintViolation<AuthProperties.Admin>> atLimit = validator.validate(new AuthProperties.Admin("teacher", "a".repeat(72)));
            Set<ConstraintViolation<AuthProperties.Admin>> aboveLimit = validator.validate(new AuthProperties.Admin("teacher", "a".repeat(73)));

            assertThat(atLimit).isEmpty();
            assertThat(aboveLimit).extracting(v -> v.getPropertyPath().toString()).containsExactly("password");
        }
    }
}

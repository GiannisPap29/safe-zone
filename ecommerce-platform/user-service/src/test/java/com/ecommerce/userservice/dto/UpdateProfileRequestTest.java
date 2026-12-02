package com.ecommerce.userservice.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

// The "name" rule: optional, but when sent it must contain a non-blank character (safe-zone: linear regex, S8786).
class UpdateProfileRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @Test
    void acceptsNamesWithAVisibleCharacter() {
        assertThat(nameViolations("Anna")).isEmpty();
        assertThat(nameViolations("  Anna Papadopoulou  ")).isEmpty();
        assertThat(nameViolations("\tA")).isEmpty();
    }

    @Test
    void rejectsEmptyAndBlankNames() {
        assertThat(nameViolations("")).extracting(ConstraintViolation::getMessage).containsExactly("must not be blank");
        assertThat(nameViolations("   ")).extracting(ConstraintViolation::getMessage)
                .containsExactly("must not be blank");
        assertThat(nameViolations("\t \t")).extracting(ConstraintViolation::getMessage)
                .containsExactly("must not be blank");
    }

    @Test
    void nameIsOptional() {
        assertThat(nameViolations(null)).isEmpty();
    }

    @Test
    void longBlankInputIsRejectedQuickly() {
        // A backtracking pattern would slow down here; the possessive one stays linear.
        String blank = " ".repeat(50_000);
        long start = System.nanoTime();

        Set<ConstraintViolation<UpdateProfileRequest>> violations = nameViolations(blank);

        assertThat(violations).isNotEmpty();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(1));
    }

    private static Set<ConstraintViolation<UpdateProfileRequest>> nameViolations(String name) {
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setName(name);
        return validator.validateProperty(request, "name");
    }
}

package com.github.aliandr13.zenmo.category.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.assertj.core.api.Assertions.assertThat;

class CategoryRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"#fff", "#FFF", "#0aF", "#00aa00", "#AbCdEf"})
    void acceptsMissingOrHexColor(String color) {
        assertThat(validator.validate(new CategoryRequest("Food", null, color))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "red", "fff", "#ff", "#ffff", "#fffffff", "#ggg", "#00aa00 ", " #fff", "#fff\n"})
    void rejectsInvalidColor(String color) {
        Set<ConstraintViolation<CategoryRequest>> violations =
                validator.validate(new CategoryRequest("Food", null, color));

        assertThat(violations).singleElement().satisfies(v -> {
            assertThat(v.getPropertyPath()).hasToString("color");
            assertThat(v.getMessage()).contains("hex color");
        });
    }
}

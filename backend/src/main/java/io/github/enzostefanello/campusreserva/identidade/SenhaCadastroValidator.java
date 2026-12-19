package io.github.enzostefanello.campusreserva.identidade;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.nio.charset.StandardCharsets;

public class SenhaCadastroValidator implements ConstraintValidator<SenhaCadastroValida, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        // @NotBlank handles null and blank values. Count Unicode characters, not UTF-16 code units.
        return value == null || (value.codePointCount(0, value.length()) >= 8
                && value.getBytes(StandardCharsets.UTF_8).length <= 72);
    }
}

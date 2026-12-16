package com.eventregistration.unit;

import com.eventregistration.dto.request.RegisterRequest;
import com.eventregistration.validation.PasswordMatchesValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link PasswordMatchesValidator}.
 */
@ExtendWith(MockitoExtension.class)
class PasswordMatchesValidatorTest {

    private final PasswordMatchesValidator validator = new PasswordMatchesValidator();

    @Mock
    private ConstraintValidatorContext context;

    @Mock
    private ConstraintValidatorContext.ConstraintViolationBuilder builder;

    @Mock
    private ConstraintValidatorContext.ConstraintViolationBuilder.NodeBuilderCustomizableContext nodeBuilder;

    @Test
    void returnsTrueWhenPasswordsMatch() {
        RegisterRequest req = new RegisterRequest();
        req.setPassword("Secret123!");
        req.setConfirmPassword("Secret123!");
        assertTrue(validator.isValid(req, context));
    }

    @Test
    void returnsFalseWhenPasswordsDiffer() {
        when(context.getDefaultConstraintMessageTemplate()).thenReturn("Passwords do not match");
        when(context.buildConstraintViolationWithTemplate(anyString())).thenReturn(builder);
        when(builder.addPropertyNode("confirmPassword")).thenReturn(nodeBuilder);
        when(nodeBuilder.addConstraintViolation()).thenReturn(context);

        RegisterRequest req = new RegisterRequest();
        req.setPassword("Secret123!");
        req.setConfirmPassword("Different123!");
        assertFalse(validator.isValid(req, context));
    }
}

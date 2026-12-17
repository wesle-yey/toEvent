package com.wesleyey.toEvent.controllers;

import com.wesleyey.toEvent.DTOs.ChangePasswordDTO;
import com.wesleyey.toEvent.DTOs.UserPreferencesDTO;
import com.wesleyey.toEvent.DTOs.UserResponseDTO;
import com.wesleyey.toEvent.exception.ErrorResponse;
import com.wesleyey.toEvent.exception.UserAlreadyExistsException;
import com.wesleyey.toEvent.exception.UserNotFoundException;
import com.wesleyey.toEvent.models.User;
import com.wesleyey.toEvent.services.AuthCookieService;
import com.wesleyey.toEvent.services.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final AuthCookieService authCookieService;

    public UserController(UserService userService, AuthCookieService authCookieService) {
        this.userService = userService;
        this.authCookieService = authCookieService;
    }

    @GetMapping
    public UserResponseDTO getUser(@AuthenticationPrincipal User user) {
        return userService.getUser(user.getId());
    }

    @PutMapping("/preferences")
    public UserResponseDTO updatePreferences(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid UserPreferencesDTO preferencesDTO) {
        return userService.updatePreferences(user.getId(), preferencesDTO);
    }

    @PutMapping("/password")
    public ResponseEntity<Map<String, String>> changePassword(
            @AuthenticationPrincipal User user,
            @RequestBody @Valid ChangePasswordDTO dto) {
        userService.changePassword(user.getId(), dto);
        return ResponseEntity.ok(Map.of("message", "Senha atualizada com sucesso."));
    }

    @DeleteMapping
    public ResponseEntity<Void> deleteUser(@AuthenticationPrincipal User user) {
        userService.deleteUser(user.getId());
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, authCookieService.clear().toString())
                .build();
    }

    // ----- EXCEPTION HANDLERS -----
    @ExceptionHandler(UserNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handleUserNotFound(UserNotFoundException ex, HttpServletRequest request) {
        return new ErrorResponse(HttpStatus.NOT_FOUND.value(), ex.getMessage())
                .withPath(request.getRequestURI());
    }

    @ExceptionHandler(UserAlreadyExistsException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleUserAlreadyExists(UserAlreadyExistsException ex,
                                                 HttpServletRequest request) {
        return new ErrorResponse(HttpStatus.CONFLICT.value(), ex.getMessage())
                .withPath(request.getRequestURI());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        return new ErrorResponse(HttpStatus.BAD_REQUEST.value(), ex.getMessage())
                .withPath(request.getRequestURI());
    }
}

package com.agri.controller;

import com.agri.common.ApiResponse;
import com.agri.security.Actor;
import com.agri.security.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @GetMapping("/captcha")
    public ResponseEntity<ApiResponse<AuthService.Captcha>> captcha() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(auth.captcha()));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthService.LoginResult>> login(@RequestBody @Valid AuthService.LoginInput input) {
        auth.consumeCaptcha(input);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(auth.login(input)));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestAttribute String sessionId) {
        auth.logout(sessionId);
        return ApiResponse.success(null);
    }

    @GetMapping("/me")
    public ApiResponse<Actor> me(@RequestAttribute Actor actor) {
        return ApiResponse.success(actor);
    }

    @PutMapping("/password")
    public ApiResponse<Void> password(@RequestAttribute Actor actor, @RequestBody @Valid AuthService.PasswordInput input) {
        auth.changePassword(actor, input);
        return ApiResponse.success(null);
    }
}

package com.astroluxeon.usccourseplanner.controller;

import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesRequest;
import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesResponse;
import com.astroluxeon.usccourseplanner.service.CurrentUserService;
import com.astroluxeon.usccourseplanner.service.PreferencesService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The signed-in student's scheduling preferences. There is no user id in the URL: the account
 * always comes from the session. Guests keep preferences in the browser instead.
 *
 * <ul>
 *   <li>GET /api/preferences: saved preferences, or empty ones with saved=false</li>
 *   <li>PUT /api/preferences: replace all preferences; 400 {"error": "..."} if a rule is broken</li>
 *   <li>DELETE /api/preferences: go back to the defaults</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/preferences")
public class PreferencesController {

    private final PreferencesService preferencesService;
    private final CurrentUserService currentUserService;

    public PreferencesController(PreferencesService preferencesService, CurrentUserService currentUserService) {
        this.preferencesService = preferencesService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public PreferencesResponse get() {
        return preferencesService.getPreferences(currentUserService.requireUserId());
    }

    @PutMapping
    public PreferencesResponse save(@RequestBody PreferencesRequest request) {
        return preferencesService.savePreferences(currentUserService.requireUserId(), request);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset() {
        preferencesService.resetPreferences(currentUserService.requireUserId());
    }
}

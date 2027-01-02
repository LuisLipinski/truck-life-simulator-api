package com.luislipinski.trucklife.phase0.api;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.identity.application.AccountAuthorization;
import com.luislipinski.trucklife.identity.application.AuthenticatedAccount;
import com.luislipinski.trucklife.identity.config.AccessTokenAuthenticationFilter;
import com.luislipinski.trucklife.identity.domain.UserRole;
import com.luislipinski.trucklife.phase0.application.CourierEmploymentOperations;
import com.luislipinski.trucklife.phase0.application.CourierEmploymentOperations.Employment;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/careers/{careerId}/courier-employment")
@Tag(name = "Phase 0 employment", description = "How a courier leaves a company or joins another one")
@SecurityRequirement(name = "bearerAuth")
public class CourierEmploymentController {
    private final AccountAuthorization authorization;
    private final CourierEmploymentOperations operations;

    public CourierEmploymentController(AccountAuthorization authorization, CourierEmploymentOperations operations) {
        this.authorization = authorization;
        this.operations = operations;
    }

    @PostMapping(path = "/resignation", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Leave the courier company, receive what it owes and work only on the own account")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The courier is self-employed"),
            @ApiResponse(responseCode = "400", description = "Resignation data is invalid"),
            @ApiResponse(responseCode = "401", description = "Access token missing or invalid"),
            @ApiResponse(responseCode = "404", description = "Career not found for this owner and game"),
            @ApiResponse(responseCode = "409", description = "No owned car, open week or no company to leave")
    })
    public ResponseEntity<Employment> resign(
            @PathVariable("careerId") UUID careerId,
            @RequestParam(name = "game") CareerGame game,
            @Valid @RequestBody ResignRequest body,
            HttpServletRequest servletRequest
    ) {
        return ok(operations.resign(account(servletRequest).userId(), game, careerId,
                new CourierEmploymentOperations.ResignCommand(body.effectiveDay(), body.expectedOperationalWeek())));
    }

    @PostMapping(path = "/hiring", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Join a courier company again")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The courier has a company"),
            @ApiResponse(responseCode = "400", description = "Hiring data is invalid"),
            @ApiResponse(responseCode = "401", description = "Access token missing or invalid"),
            @ApiResponse(responseCode = "404", description = "Career not found for this owner and game"),
            @ApiResponse(responseCode = "409", description = "Open week or courier already employed")
    })
    public ResponseEntity<Employment> hire(
            @PathVariable("careerId") UUID careerId,
            @RequestParam(name = "game") CareerGame game,
            @Valid @RequestBody HireRequest body,
            HttpServletRequest servletRequest
    ) {
        return ok(operations.hire(account(servletRequest).userId(), game, careerId,
                new CourierEmploymentOperations.HireCommand(body.companyName(), body.effectiveDay(), body.expectedOperationalWeek())));
    }

    private ResponseEntity<Employment> ok(Employment employment) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(employment);
    }

    private AuthenticatedAccount account(HttpServletRequest request) {
        AuthenticatedAccount account =
                (AuthenticatedAccount) request.getAttribute(AccessTokenAuthenticationFilter.AUTHENTICATED_ACCOUNT_ATTRIBUTE);
        authorization.requireAnyRole(account, UserRole.USER, UserRole.ADMIN);
        return account;
    }
}

package com.luislipinski.trucklife.phase0.api;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.identity.application.AccountAuthorization;
import com.luislipinski.trucklife.identity.application.AuthenticatedAccount;
import com.luislipinski.trucklife.identity.config.AccessTokenAuthenticationFilter;
import com.luislipinski.trucklife.identity.domain.UserRole;
import com.luislipinski.trucklife.phase0.application.CdlOperations;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/careers/{careerId}/cdl")
@Tag(name = "Phase 0 CDL", description = "How a courier becomes a trucker")
@SecurityRequirement(name = "bearerAuth")
public class CdlController {
    private final AccountAuthorization authorization;
    private final CdlOperations operations;

    public CdlController(AccountAuthorization authorization, CdlOperations operations) {
        this.authorization = authorization;
        this.operations = operations;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Show the CDL school price and what a carrier requires to pay it")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "CDL status"),
            @ApiResponse(responseCode = "401", description = "Access token missing or invalid"),
            @ApiResponse(responseCode = "404", description = "Career not found for this owner and game")
    })
    public ResponseEntity<CdlOperations.Status> status(
            @PathVariable("careerId") UUID careerId,
            @RequestParam(name = "game") CareerGame game,
            HttpServletRequest servletRequest
    ) {
        return ok(operations.status(account(servletRequest).userId(), game, careerId));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Obtain the CDL, leave the courier company and start Phase 1 in a carrier")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "CDL obtained"),
            @ApiResponse(responseCode = "400", description = "CDL data is invalid"),
            @ApiResponse(responseCode = "401", description = "Access token missing or invalid"),
            @ApiResponse(responseCode = "404", description = "Career not found for this owner and game"),
            @ApiResponse(responseCode = "409", description = "The career does not meet the requirements yet")
    })
    public ResponseEntity<CdlOperations.Status> obtain(
            @PathVariable("careerId") UUID careerId,
            @RequestParam(name = "game") CareerGame game,
            @Valid @RequestBody ObtainCdlRequest body,
            HttpServletRequest servletRequest
    ) {
        return ok(operations.obtain(account(servletRequest).userId(), game, careerId, new CdlOperations.ObtainCommand(
                body.funding(), body.carrierName(), body.effectiveDay(), body.expectedOperationalWeek(), body.expectedBalance())));
    }

    private ResponseEntity<CdlOperations.Status> ok(CdlOperations.Status status) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(status);
    }

    private AuthenticatedAccount account(HttpServletRequest request) {
        AuthenticatedAccount account =
                (AuthenticatedAccount) request.getAttribute(AccessTokenAuthenticationFilter.AUTHENTICATED_ACCOUNT_ATTRIBUTE);
        authorization.requireAnyRole(account, UserRole.USER, UserRole.ADMIN);
        return account;
    }
}

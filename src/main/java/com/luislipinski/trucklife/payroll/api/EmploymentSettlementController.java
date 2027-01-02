package com.luislipinski.trucklife.payroll.api;

import com.luislipinski.trucklife.career.domain.CareerGame;
import com.luislipinski.trucklife.identity.application.AccountAuthorization;
import com.luislipinski.trucklife.identity.application.AuthenticatedAccount;
import com.luislipinski.trucklife.identity.config.AccessTokenAuthenticationFilter;
import com.luislipinski.trucklife.identity.domain.UserRole;
import com.luislipinski.trucklife.payroll.application.EmploymentSettlementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/careers/{careerId}/employment-settlement")
@Tag(name = "Employment settlement", description = "What the current company owes a driver who leaves it")
@SecurityRequirement(name = "bearerAuth")
public class EmploymentSettlementController {
    private final AccountAuthorization authorization;
    private final EmploymentSettlementService settlementService;

    public EmploymentSettlementController(AccountAuthorization authorization, EmploymentSettlementService settlementService) {
        this.authorization = authorization;
        this.settlementService = settlementService;
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Quote what the driver receives by leaving the current company now")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Settlement quote"),
            @ApiResponse(responseCode = "401", description = "Access token missing or invalid"),
            @ApiResponse(responseCode = "404", description = "Career not found for this owner and game"),
            @ApiResponse(responseCode = "409", description = "The career has no employer anymore")
    })
    public ResponseEntity<EmploymentSettlementResponse> quote(
            @PathVariable("careerId") UUID careerId,
            @RequestParam(name = "game") CareerGame game,
            HttpServletRequest servletRequest
    ) {
        AuthenticatedAccount account = (AuthenticatedAccount) servletRequest.getAttribute(
                AccessTokenAuthenticationFilter.AUTHENTICATED_ACCOUNT_ATTRIBUTE);
        authorization.requireAnyRole(account, UserRole.USER, UserRole.ADMIN);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(EmploymentSettlementResponse.from(settlementService.quoteForOwner(account.userId(), game, careerId)));
    }
}

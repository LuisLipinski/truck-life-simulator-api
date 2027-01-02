package com.luislipinski.trucklife.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"info.app.commit=test-commit","info.app.branch=test-branch"})
@AutoConfigureRestTestClient @ActiveProfiles("test") @Testcontainers
class PostgresMigrationTest {
    @Container @ServiceConnection static final PostgreSQLContainer POSTGRES=new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"));
    @Autowired JdbcTemplate jdbcTemplate;@Autowired RestTestClient restTestClient;

    @Test void appliesAllDomainMigrationsThroughCourierOwnAccountV23(){
        Integer tableCount=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='public' AND table_name IN (
                'platform_metadata','users','refresh_tokens','user_action_tokens','careers','career_events','trips','payroll_periods','payslips','payslip_lines',
                'incidents','incident_payslip_deductions','academy_progress','qualifications','monthly_expenses','monthly_expense_applications','emergency_reserve','emergency_reserve_events','ledger_entries',
                'financial_contracts','financial_installments','financial_payments','financial_contract_events','career_import_operations','career_import_archives','trip_drafts','plans','plan_features','subscriptions','career_vehicles','phase2_transitions','carrier_contracts')
                """,Integer.class);
        String latest=jdbcTemplate.queryForObject("SELECT version FROM flyway_schema_history WHERE success=TRUE AND version IS NOT NULL ORDER BY installed_rank DESC LIMIT 1",String.class);
        assertThat(tableCount).isEqualTo(32);assertThat(latest).isEqualTo("23");
        assertThat(columns("careers")).contains("current_phase","current_operational_week","current_payroll_month","dangerous_goods_qualified",
                "payroll_level1_gross_override","payroll_route_overrun_rate_override","payroll_benefits_override","payroll_per_diem_rate_override");
        assertThat(columns("payslips")).contains("incident_deduction_amount","reserve_interest_amount","reserve_contribution_amount","balance_credit_amount","context_snapshot_json");
        assertThat(columns("monthly_expenses")).contains("career_id","expense_type","category","amount","included","display_currency","policy_version","context_snapshot_json","version");
        assertThat(columns("monthly_expense_applications")).contains("id","career_id","operational_week","payroll_month","amount","context_snapshot_json","applied_at");
        assertThat(columns("emergency_reserve")).contains("career_id","balance","annual_yield_rate","auto_contribution_enabled","auto_contribution_amount","display_currency","version");
        assertThat(columns("emergency_reserve_events")).contains("id","career_id","payslip_id","event_type","amount","balance_before","balance_after","operational_week","payroll_month","reason","recorded_at");
        assertThat(columns("ledger_entries")).contains("id","career_id","entry_type","source_type","source_id","entry_order","operational_week","payroll_month","amount","balance_delta","reserve_delta","balance_before","balance_after","reserve_balance_before","reserve_balance_after","display_currency","description","metadata_json","recorded_at");
        assertThat(columnType("ledger_entries","entry_order")).isEqualTo("integer");
        assertThat(columns("financial_contracts")).contains("career_id","vehicle_id","origination_operation_id","product_type","status","policy_version","policy_source","policy_reference_as_of","rate_basis","jurisdiction_country_code","jurisdiction_state_code","jurisdiction_city","requested_amount","principal","down_payment","annual_interest_rate","payment_frequency","term_periods","current_schedule_version","remaining_principal","policy_snapshot_json","version");
        assertThat(columns("career_vehicles")).contains("id","career_id","acquisition_operation_id","make","model","model_year","initial_odometer","purchase_price","display_currency","vehicle_condition","purchase_country_code","purchase_state_code","acquisition_type","status","acquired_operational_week","acquired_payroll_month","created_at","updated_at","version");
        assertThat(columns("financial_installments")).contains("contract_id","schedule_version","installment_number","due_operational_week","due_payroll_month","scheduled_amount","principal_amount","interest_amount","paid_amount","principal_paid","interest_paid","status");
        assertThat(columns("financial_payments")).contains("contract_id","operation_id","payment_type","amount","principal_amount","interest_amount","fee_amount","balance_before","balance_after","operational_week","payroll_month","recorded_at");
        assertThat(columns("financial_contract_events")).contains("contract_id","event_type","operational_week","payroll_month","metadata_json","recorded_at");
        assertThat(columns("career_import_operations")).contains("id","user_id","operation_id","source_career_id","game_id","source_version","snapshot_sha256","status","imported_career_id","result_summary_json","created_at","updated_at");
        assertThat(columns("career_import_archives")).contains("import_operation_id","career_id","source_version","snapshot_json","archived_at");
        assertThat(columns("trip_drafts")).contains("career_id","operational_week","payload_json","updated_at");
        assertThat(columns("plans")).contains("id","code","name","active","price_cents","currency","billing_period","created_at");
        assertThat(columns("plan_features")).contains("id","plan_id","feature_code","enabled","limit_value");
        assertThat(columns("subscriptions")).contains("id","user_id","plan_id","status","started_at","current_period_start","current_period_end","cancel_at_period_end","canceled_at","created_at","updated_at","version");
        assertThat(columns("phase2_transitions")).contains("id","career_id","completion_operation_id","status","previous_company_name","termination_reason","termination_country_code","termination_state_code","employment_start_operational_week","termination_operational_week","termination_effective_day","statutory_settlement_amount","display_currency","policy_version","policy_source","policy_summary","policy_snapshot_json","selected_affiliation","completed_at","created_at","updated_at","version");
        assertThat(columns("carrier_contracts")).contains("id","career_id","transition_id","status","carrier_name","affiliation_origin","jurisdiction_country_code","jurisdiction_state_code","compensation_rule_key","compensation_policy_status","started_operational_week","started_effective_day","created_at","updated_at","version");
        List<String> indexes=jdbcTemplate.queryForList("SELECT indexname FROM pg_indexes WHERE schemaname='public'",String.class);
        assertThat(indexes).contains("idx_careers_user_game_created_at","idx_trips_career_week_created_at","idx_payslips_career_generated_at","idx_incidents_career_recorded_at","idx_academy_progress_career_completed","idx_qualifications_career_acquired","idx_monthly_expenses_career_type","idx_monthly_expense_applications_career_applied","idx_emergency_reserve_events_career_recorded","idx_ledger_entries_career_recorded","idx_ledger_entries_career_type","idx_financial_contracts_career_status","idx_financial_installments_contract_due","idx_financial_payments_contract_recorded","idx_financial_contract_events_contract_recorded","idx_career_import_operations_user_created","idx_career_import_operations_imported_career","idx_career_import_archives_archived_at","idx_plan_features_plan","idx_subscriptions_user_status","uq_subscriptions_user_open","idx_career_vehicles_career_created","uq_career_vehicles_active","uq_financial_contracts_vehicle","idx_career_vehicles_purchase_jurisdiction","idx_phase2_transitions_status","idx_carrier_contracts_career_created","uq_carrier_contracts_active");
        assertThat(constraints("careers")).contains("chk_careers_payroll_level1_gross_override","chk_careers_payroll_route_overrun_rate_override","chk_careers_payroll_benefits_override","chk_careers_payroll_per_diem_rate_override");
        assertThat(constraints("monthly_expenses")).contains("fk_monthly_expenses_career","chk_monthly_expenses_type","chk_monthly_expenses_category","uq_monthly_expenses_career_category");
        assertThat(constraints("emergency_reserve_events")).contains("fk_emergency_reserve_events_career","fk_emergency_reserve_events_payslip","chk_emergency_reserve_events_type","uq_emergency_reserve_payslip_event");
        assertThat(constraints("payslips")).contains("chk_payslips_reserve_interest","chk_payslips_reserve_contribution","chk_payslips_balance_credit");
        assertThat(constraints("ledger_entries")).contains("fk_ledger_entries_career","chk_ledger_entries_type","chk_ledger_entries_source","chk_ledger_entries_balance","chk_ledger_entries_reserve_snapshot","uq_ledger_entries_source");
        assertThat(constraints("financial_contracts")).contains("fk_financial_contracts_career","fk_financial_contracts_vehicle","chk_financial_contracts_product","chk_financial_contracts_status","chk_financial_contracts_snapshot","chk_financial_contracts_vehicle_product");
        assertThat(constraints("career_vehicles")).contains("fk_career_vehicles_career","uq_career_vehicles_operation","chk_career_vehicles_make","chk_career_vehicles_model","chk_career_vehicles_year","chk_career_vehicles_odometer","chk_career_vehicles_price","chk_career_vehicles_currency","chk_career_vehicles_acquisition_type","chk_career_vehicles_status","chk_career_vehicles_week","chk_career_vehicles_month","chk_career_vehicles_condition","chk_career_vehicles_purchase_country","chk_career_vehicles_purchase_state");
        assertThat(constraints("careers")).contains("chk_careers_current_phase");
        assertThat(constraints("financial_installments")).contains("fk_financial_installments_contract","uq_financial_installments_schedule","chk_financial_installments_due","chk_financial_installments_paid_parts");
        assertThat(constraints("financial_payments")).contains("fk_financial_payments_contract","chk_financial_payments_type","chk_financial_payments_balance");
        assertThat(constraints("career_import_operations")).contains("fk_career_import_operations_user","fk_career_import_operations_career","uq_career_import_operations_user_operation","uq_career_import_operations_user_source","chk_career_import_operations_game","chk_career_import_operations_source_version","chk_career_import_operations_hash","chk_career_import_operations_status","chk_career_import_operations_completion","chk_career_import_operations_summary");
        assertThat(constraints("career_import_archives")).contains("fk_career_import_archives_operation","fk_career_import_archives_career","chk_career_import_archives_source_version","chk_career_import_archives_snapshot");
        assertThat(constraints("trip_drafts")).contains("fk_trip_drafts_career","chk_trip_drafts_week","chk_trip_drafts_payload");
        assertThat(constraints("plans")).contains("chk_plans_code","chk_plans_price","chk_plans_currency");
        assertThat(constraints("plan_features")).contains("fk_plan_features_plan","uq_plan_features_plan_code","chk_plan_features_code","chk_plan_features_limit");
        assertThat(constraints("subscriptions")).contains("fk_subscriptions_user","fk_subscriptions_plan","chk_subscriptions_status","chk_subscriptions_period");
        assertThat(constraints("phase2_transitions")).contains("fk_phase2_transitions_career","uq_phase2_transitions_career","uq_phase2_transitions_operation","chk_phase2_transitions_status","chk_phase2_transitions_reason","chk_phase2_transitions_start_week","chk_phase2_transitions_end_week","chk_phase2_transitions_day","chk_phase2_transitions_settlement","chk_phase2_transitions_currency","chk_phase2_transitions_affiliation","chk_phase2_transitions_completion");
        assertThat(constraints("carrier_contracts")).contains("fk_carrier_contracts_career","fk_carrier_contracts_transition","uq_carrier_contracts_transition","chk_carrier_contracts_status","chk_carrier_contracts_origin","chk_carrier_contracts_name","chk_carrier_contracts_rule_key","chk_carrier_contracts_policy_status","chk_carrier_contracts_week","chk_carrier_contracts_day");
    }

    @Test void exposesTheAppliedFlywayStateWithoutSensitiveDatabaseData(){
        restTestClient.get().uri("/actuator/info").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.app.commit").isEqualTo("test-commit").jsonPath("$.app.branch").isEqualTo("test-branch")
                .jsonPath("$.databaseSchema.currentVersion").isEqualTo("23").jsonPath("$.databaseSchema.pendingMigrations").isEqualTo(0);
    }

    private List<String> columns(String table){return jdbcTemplate.queryForList("SELECT column_name FROM information_schema.columns WHERE table_schema='public' AND table_name=? ORDER BY ordinal_position",String.class,table);}
    private String columnType(String table,String column){return jdbcTemplate.queryForObject("SELECT data_type FROM information_schema.columns WHERE table_schema='public' AND table_name=? AND column_name=?",String.class,table,column);}
    private List<String> constraints(String table){return jdbcTemplate.queryForList("SELECT constraint_name FROM information_schema.table_constraints WHERE table_schema='public' AND table_name=?",String.class,table);}
}

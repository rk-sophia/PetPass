package com.petpass.tutor.voucher;

import android.content.Context;

import com.petpass.tutor.R;

public final class PortalPlanStatus {
    private PortalPlanStatus() {}

    public static CharSequence display(Context context, PortalPlans.Result<PortalPlans.Subscription> result) {
        if (result.error != null) {
            return error(context, result, R.string.plans_status_error);
        }
        PortalPlans.Subscription plan = result.value;
        if (plan.pending()) {
            return context.getText(R.string.plans_status_requested) + "\n"
                    + context.getText(R.string.plans_status_waiting_for_store);
        }
        if (!plan.active()) {
            return context.getText(plan.status == null ? R.string.plans_status_none : R.string.plans_status_inactive);
        }
        return context.getString(R.string.plans_status_with_quota, context.getText(R.string.plans_status_active),
                plan.quota.restantes, plan.quota.total);
    }

    public static CharSequence error(Context context, PortalPlans.Result<?> result, int fallback) {
        switch (result.error) {
            case REGISTRATION_REQUIRED: return context.getText(R.string.voucher_registration_required);
            case FORBIDDEN_ROLE: return context.getText(R.string.voucher_forbidden_role);
            case ACCOUNT_NOT_ACTIVE: return context.getText(R.string.voucher_account_not_active);
            case TERMS_REQUIRED: return context.getText(R.string.voucher_terms_required);
            case SESSION_EXPIRED: return context.getText(R.string.voucher_session_expired);
            case NETWORK_ERROR: return context.getText(R.string.voucher_network_error);
            case API_NOT_CONFIGURED: return context.getText(R.string.voucher_api_not_configured);
            case MERCHANT_NOT_ACTIVE: return context.getText(R.string.plans_store_unavailable);
            case PLAN_NOT_FOUND: return context.getText(R.string.voucher_plan_not_found);
            case RATE_LIMITED: return context.getText(R.string.voucher_rate_limited);
            case SUBSCRIPTION_ALREADY_ACTIVE: return context.getText(R.string.plans_enrollment_exists);
            case ENROLLMENT_UNCERTAIN: return context.getText(R.string.plans_enrollment_uncertain);
            default: return context.getText(fallback);
        }
    }
}

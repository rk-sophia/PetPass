package com.petpass.tutor;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import com.petpass.tutor.voucher.PortalPlanStatus;
import com.petpass.tutor.voucher.PortalPlans;
import com.petpass.tutor.voucher.PortalPlans.Plan;
import com.petpass.tutor.voucher.PortalPlans.Result;
import com.petpass.tutor.voucher.PortalPlans.Subscription;
import com.petpass.tutor.voucher.PortalPlans.Unit;
import com.petpass.tutor.voucher.PortalPlans.UnitsPage;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class PlanosActivity extends AppCompatActivity {
    private PlansModel model;
    private ScrollView scroll;
    private View overview, enrollment;
    private TextView status, details, message, selectedPlan, selectedStore, enrollmentMessage, enrollmentTitle;
    private LinearLayout catalog, units;
    private Button refresh, previous, next, retry, submit, change, cancel;
    private List<Plan> renderedPlans;
    private List<Unit> renderedUnits;
    private boolean renderedRequestable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_planos);
        scroll = findViewById(R.id.plansRoot);
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(scroll);
        model = new ViewModelProvider(this).get(PlansModel.class);
        overview = findViewById(R.id.plansOverview);
        enrollment = findViewById(R.id.enrollmentPanel);
        status = findViewById(R.id.plansStatus);
        details = findViewById(R.id.plansDetails);
        message = findViewById(R.id.plansMessage);
        catalog = findViewById(R.id.plansCatalog);
        refresh = findViewById(R.id.plansRefresh);
        enrollmentTitle = findViewById(R.id.enrollmentTitle);
        selectedPlan = findViewById(R.id.enrollmentPlan);
        selectedStore = findViewById(R.id.enrollmentStore);
        enrollmentMessage = findViewById(R.id.enrollmentMessage);
        units = findViewById(R.id.enrollmentUnits);
        previous = findViewById(R.id.enrollmentPrevious);
        next = findViewById(R.id.enrollmentNext);
        retry = findViewById(R.id.enrollmentRetry);
        submit = findViewById(R.id.enrollmentSubmit);
        change = findViewById(R.id.enrollmentChange);
        cancel = findViewById(R.id.enrollmentCancel);

        refresh.setOnClickListener(view -> model.load());
        previous.setOnClickListener(view -> loadUnits(model.page - 1));
        next.setOnClickListener(view -> loadUnits(model.page + 1));
        retry.setOnClickListener(view -> loadUnits(model.page));
        submit.setOnClickListener(view -> model.submit());
        change.setOnClickListener(view -> {
            model.select(null);
            scroll.scrollTo(0, 0);
        });
        cancel.setOnClickListener(view -> closeEnrollment());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (model.plan == null) finish();
                else if (!model.sending) closeEnrollment();
            }
        });
        model.changed.observe(this, ignored -> render());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (model.plan == null) model.load();
        else model.refreshStatus();
    }

    private void closeEnrollment() {
        model.clearSelection();
        model.load();
        scroll.scrollTo(0, 0);
    }

    private void loadUnits(int page) {
        model.loadUnits(page);
        scroll.scrollTo(0, 0);
    }

    private void render() {
        boolean choosing = model.plan != null;
        boolean changedScreen = (enrollment.getVisibility() == View.VISIBLE) != choosing;
        show(overview, !choosing);
        show(enrollment, choosing);
        if (changedScreen) scroll.scrollTo(0, 0);
        if (choosing) renderEnrollment();
        else renderOverview();
    }

    private void renderOverview() {
        Result<Subscription> current = model.current;
        status.setText(current == null ? getText(R.string.plans_status_loading)
                : PortalPlanStatus.display(this, current));
        Subscription subscription = current == null ? null : current.value;
        boolean hasPlan = subscription != null && subscription.status != null;
        show(details, hasPlan);
        if (hasPlan) {
            String planName = subscription.planoCodigo;
            if (model.plans != null && model.plans.value != null) {
                planName = model.plans.value.stream().filter(plan -> plan.codigo.equals(subscription.planoCodigo))
                        .map(plan -> plan.nome).findFirst().orElse(planName);
            }
            details.setText(getString(R.string.plans_plan_selected, planName)
                    + (subscription.unidade == null ? "" : "\n" + selectedUnit(subscription.unidade)));
        }

        Result<List<Plan>> plans = model.plans;
        refresh.setEnabled(plans != null && current != null);
        CharSequence catalogMessage = null;
        if (plans == null) catalogMessage = getText(R.string.plans_loading);
        else if (plans.value == null) catalogMessage = PortalPlanStatus.error(this, plans, R.string.plans_protocol_error);
        else if (plans.value.isEmpty()) catalogMessage = getText(R.string.plans_catalog_empty);
        message.setText(catalogMessage);
        show(message, catalogMessage != null);
        renderCatalog(plans == null ? null : plans.value, subscription != null && !hasPlan);
    }

    private void renderCatalog(List<Plan> plans, boolean canRequest) {
        if (renderedPlans == plans && renderedRequestable == canRequest) return;
        renderedPlans = plans;
        renderedRequestable = canRequest;
        catalog.removeAllViews();
        if (plans == null) return;
        for (Plan plan : plans) {
            View card = getLayoutInflater().inflate(R.layout.item_plano_portal, catalog, false);
            ((TextView) card.findViewById(R.id.planName)).setText(plan.nome);
            ((TextView) card.findViewById(R.id.planLimit)).setText(getResources().getQuantityString(
                    R.plurals.plans_monthly_quota, plan.vouchersMes, plan.vouchersMes));
            TextView services = card.findViewById(R.id.planServices);
            services.setText(plan.servicos.stream().map(service -> service.nome).collect(Collectors.joining(" · ")));
            show(services, !plan.servicos.isEmpty());
            Button action = card.findViewById(R.id.planRequest);
            show(action, canRequest);
            action.setOnClickListener(view -> model.choosePlan(plan));
            catalog.addView(card);
        }
    }

    private void renderEnrollment() {
        selectedPlan.setText(getString(R.string.plans_plan_selected, model.plan.nome));
        boolean reviewing = model.unit != null;
        enrollmentTitle.setText(reviewing ? R.string.plans_review_request : R.string.plans_choose_store);
        Result<UnitsPage> result = model.units;
        UnitsPage page = result == null ? null : result.value;
        show(units, !reviewing);
        show(previous, !reviewing && page != null && page.page > 0);
        show(next, !reviewing && page != null && page.hasNext());
        show(retry, !reviewing && result != null && (page == null || page.itens.isEmpty()));
        show(selectedStore, reviewing);
        show(submit, reviewing);
        show(change, reviewing);
        submit.setEnabled(!model.sending);
        submit.setText(model.sending ? R.string.plans_submitting : R.string.plans_submit);
        change.setEnabled(!model.sending);
        cancel.setEnabled(!model.sending);
        if (reviewing) selectedStore.setText(selectedUnit(model.unit));

        CharSequence feedback = null;
        if (model.submissionError != null) {
            feedback = PortalPlanStatus.error(this, model.submissionError, R.string.plans_enrollment_uncertain);
        } else if (!reviewing) {
            if (result == null) feedback = getText(R.string.plans_loading_stores);
            else if (page == null) feedback = PortalPlanStatus.error(this, result, R.string.plans_stores_error);
            else if (page.itens.isEmpty()) feedback = getText(R.string.plans_stores_empty);
        }
        enrollmentMessage.setText(feedback);
        show(enrollmentMessage, feedback != null);
        renderUnits(page == null ? null : page.itens);
    }

    private void renderUnits(List<Unit> stores) {
        if (renderedUnits == stores) return;
        renderedUnits = stores;
        units.removeAllViews();
        if (stores == null) return;
        for (Unit store : stores) {
            Button button = (Button) getLayoutInflater().inflate(R.layout.item_unidade_portal, units, false);
            button.setText(store.nome + storeDetails(store));
            button.setOnClickListener(view -> {
                model.select(store);
                scroll.scrollTo(0, 0);
            });
            units.addView(button);
        }
    }

    private String selectedUnit(Unit unit) {
        return getString(R.string.plans_store_selected, unit.nome) + storeDetails(unit);
    }

    private static String storeDetails(Unit unit) {
        String address = join(", ", unit.endereco, unit.bairro, join(" - ", unit.cidade, unit.uf), unit.cep);
        String details = join("\n", address, unit.telefone);
        return details.isEmpty() ? "" : "\n" + details;
    }

    private static String join(String separator, String... parts) {
        return Stream.of(parts).filter(Objects::nonNull).filter(part -> !part.isBlank())
                .collect(Collectors.joining(separator));
    }

    private static void show(View view, boolean visible) {
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    public static final class PlansModel extends ViewModel {
        private final PortalPlans portal = new PortalPlans();
        private final MutableLiveData<Integer> changed = new MutableLiveData<>(0);
        private int revision;
        private int statusRequest, catalogRequest, unitsRequest;
        private Result<Subscription> current, submissionError;
        private Result<List<Plan>> plans;
        private Result<UnitsPage> units;
        private Plan plan;
        private Unit unit;
        private int page;
        private boolean sending;

        void load() {
            if (sending) return;
            int request = ++catalogRequest;
            plans = null;
            refreshStatus();
            portal.catalog(result -> {
                if (request != catalogRequest) return;
                plans = result;
                publish();
            });
        }

        void refreshStatus() {
            if (sending) return;
            int request = ++statusRequest;
            current = null;
            publish();
            portal.current(result -> {
                if (request != statusRequest) return;
                current = result;
                if (result.value != null && result.value.status != null) clearSelection();
                publish();
            });
        }

        void choosePlan(Plan selected) {
            plan = selected;
            select(null);
            loadUnits(0);
        }

        void loadUnits(int requestedPage) {
            int request = ++unitsRequest;
            page = requestedPage;
            units = null;
            publish();
            portal.units(page, result -> {
                if (request != unitsRequest) return;
                units = result;
                publish();
            });
        }

        void select(Unit selected) {
            unit = selected;
            submissionError = null;
            publish();
        }

        void clearSelection() {
            ++unitsRequest;
            plan = null;
            unit = null;
            units = null;
            submissionError = null;
        }

        void submit() {
            if (sending || unit == null || plan == null) return;
            ++statusRequest;
            sending = true;
            submissionError = null;
            publish();
            portal.enroll(plan.codigo, unit.id, result -> {
                sending = false;
                if (result.value != null) {
                    current = result;
                    clearSelection();
                } else {
                    submissionError = result;
                    if (result.merchantUnavailable()) {
                        unit = null;
                        loadUnits(page);
                    }
                }
                publish();
            });
        }

        private void publish() {
            changed.setValue(++revision);
        }
    }
}

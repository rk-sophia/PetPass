package com.petpass.tutor.voucher;

import com.petpass.tutor.voucher.VoucherResult.Error;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Query;

public final class PortalPlans {
    private static final int STORES_PAGE_SIZE = 20;

    interface Routes {
        @GET("v1/planos")
        Call<List<Plan>> catalog();

        @GET("v1/tutor/assinatura")
        Call<Subscription> current(@Header("Authorization") String authorization);

        @GET("v1/tutor/cotas")
        Call<Quota> quota(@Header("Authorization") String authorization);

        @GET("v1/tutor/adesoes/lojas")
        Call<UnitsPage> units(@Header("Authorization") String authorization, @Query("page") int page,
                @Query("size") int size);

        @POST("v1/tutor/adesoes")
        Call<Subscription> enroll(@Header("Authorization") String authorization, @Body RequestBody body);
    }

    public static final class Plan {
        public String codigo;
        public String nome;
        public Integer vouchersMes;
        public List<Service> servicos;

        boolean valid() {
            return hasText(codigo) && hasText(nome) && vouchersMes != null && vouchersMes >= 0
                    && servicos != null && servicos.stream().allMatch(
                            service -> service != null && hasText(service.nome));
        }
    }

    public static final class Service {
        public String nome;
    }

    public static final class Subscription {
        public String planoCodigo;
        public String status;
        public Unit unidade;
        public transient Quota quota;

        public boolean pending() {
            return "AGUARDANDO_ATIVACAO".equals(status);
        }

        public boolean active() {
            return "ATIVA".equals(status);
        }

        boolean valid() {
            return hasText(status) && hasText(planoCodigo)
                    && (unidade != null ? unidade.valid() : !pending());
        }
    }

    public static final class Unit {
        public String id;
        public String nome;
        public String endereco;
        public String bairro;
        public String cidade;
        public String uf;
        public String cep;
        public String telefone;

        boolean valid() {
            return hasText(id) && hasText(nome);
        }
    }

    public static final class UnitsPage {
        public List<Unit> itens;
        public Integer page;
        public Integer totalPaginas;

        public boolean hasNext() {
            return page + 1 < totalPaginas;
        }

        boolean valid(int requestedPage) {
            return page != null && page == requestedPage && totalPaginas != null && totalPaginas >= 0
                    && itens != null && itens.stream().allMatch(unit -> unit != null && unit.valid());
        }
    }

    private static final class Enrollment {
        final String planoCodigo;
        final String lojaId;

        Enrollment(String planoCodigo, String lojaId) {
            this.planoCodigo = planoCodigo;
            this.lojaId = lojaId;
        }
    }

    public static final class Quota {
        public String planoCodigo;
        public Long total;
        public Long restantes;

        boolean validFor(Subscription subscription) {
            return subscription.planoCodigo.equals(planoCodigo) && total != null
                    && restantes != null && restantes >= 0 && restantes <= total;
        }
    }

    public static final class Result<T> {
        public final T value;
        public final Error error;

        Result(T value, Error error) {
            this.value = value;
            this.error = error;
        }

        public boolean merchantUnavailable() {
            return error == Error.MERCHANT_NOT_ACTIVE;
        }
    }

    private final VoucherApi api;
    private final Routes routes;
    private final AtomicBoolean sending = new AtomicBoolean();

    public PortalPlans() {
        this(VoucherApi.production());
    }

    PortalPlans(VoucherApi api) {
        this.api = api;
        routes = api.routes(Routes.class);
    }

    public void checkTutor(Consumer<Result<Boolean>> callback) {
        api.withTutor(bearer -> callback.accept(new Result<>(true, null)), error -> fail(callback, error));
    }

    public void catalog(Consumer<Result<List<Plan>>> callback) {
        if (routes == null) {
            fail(callback, Error.API_NOT_CONFIGURED);
            return;
        }
        VoucherApi.enqueue(routes.catalog(), response -> {
            List<Plan> body = response.body();
            if (!response.isSuccessful()) {
                fail(callback, api.error(response, false));
            } else if (body == null || body.stream().anyMatch(plan -> plan == null || !plan.valid())) {
                fail(callback, Error.INVALID_RESPONSE);
            } else {
                callback.accept(new Result<>(body, null));
            }
        }, cause -> fail(callback, VoucherApi.readFailure(cause)));
    }

    public void current(Consumer<Result<Subscription>> callback) {
        api.withTutor(bearer -> current(bearer, callback), error -> fail(callback, error));
    }

    public void units(int page, Consumer<Result<UnitsPage>> callback) {
        api.withTutor(bearer -> VoucherApi.enqueue(routes.units(bearer, page, STORES_PAGE_SIZE), response -> {
            UnitsPage body = response.body();
            if (!response.isSuccessful()) {
                fail(callback, api.error(response, false));
            } else if (body == null || !body.valid(page)) {
                fail(callback, Error.INVALID_RESPONSE);
            } else {
                callback.accept(new Result<>(body, null));
            }
        }, cause -> fail(callback, VoucherApi.readFailure(cause))), error -> fail(callback, error));
    }

    public void enroll(String planCode, String unitId, Consumer<Result<Subscription>> callback) {
        if (!sending.compareAndSet(false, true)) return;
        Consumer<Result<Subscription>> complete = result -> {
            sending.set(false);
            callback.accept(result);
        };
        api.withTutor(bearer -> {
            RequestBody body = api.singleUseBody(new Enrollment(planCode, unitId));
            VoucherApi.enqueue(routes.enroll(bearer, body), response -> {
                if (!response.isSuccessful()) {
                    Error error = api.error(response, false);
                    if (response.code() >= 500 || error == Error.SUBSCRIPTION_ALREADY_ACTIVE) {
                        reconcile(bearer, null, error == Error.SUBSCRIPTION_ALREADY_ACTIVE
                                ? error : Error.ENROLLMENT_UNCERTAIN, complete);
                    } else {
                        fail(complete, error);
                    }
                    return;
                }
                Subscription received = response.body();
                Subscription confirmed = received != null && received.valid() && received.pending()
                        && planCode.equals(received.planoCodigo) && unitId.equals(received.unidade.id)
                        ? received : null;
                reconcile(bearer, confirmed, Error.ENROLLMENT_UNCERTAIN, complete);
            }, cause -> reconcile(bearer, null, Error.ENROLLMENT_UNCERTAIN, complete));
        }, error -> fail(complete, error));
    }

    private void reconcile(String bearer, Subscription confirmed, Error error,
            Consumer<Result<Subscription>> callback) {
        current(bearer, result -> {
            if (result.value != null && result.value.status != null) {
                callback.accept(result);
            } else if (confirmed != null && result.error != Error.SESSION_EXPIRED
                    && result.error != Error.TERMS_REQUIRED && result.error != Error.ACCESS_DENIED) {
                callback.accept(new Result<>(confirmed, null));
            } else {
                fail(callback, result.error == Error.SESSION_EXPIRED || result.error == Error.TERMS_REQUIRED
                        ? result.error : error);
            }
        });
    }

    private void current(String bearer, Consumer<Result<Subscription>> callback) {
        VoucherApi.enqueue(routes.current(bearer), response -> {
            if (!response.isSuccessful()) {
                Error error = api.error(response, false);
                if (response.code() == 404 && error == Error.SUBSCRIPTION_REQUIRED) {
                    callback.accept(new Result<>(new Subscription(), null));
                } else {
                    fail(callback, error);
                }
                return;
            }
            Subscription subscription = response.body();
            if (subscription == null || !subscription.valid()) {
                fail(callback, Error.INVALID_RESPONSE);
            } else if (subscription.active()) {
                loadQuota(bearer, subscription, callback);
            } else {
                callback.accept(new Result<>(subscription, null));
            }
        }, cause -> fail(callback, VoucherApi.readFailure(cause)));
    }

    private void loadQuota(String bearer, Subscription subscription, Consumer<Result<Subscription>> callback) {
        VoucherApi.enqueue(routes.quota(bearer), response -> {
            Quota quota = response.body();
            if (!response.isSuccessful()) {
                fail(callback, api.error(response, false));
            } else if (quota == null || !quota.validFor(subscription)) {
                fail(callback, Error.INVALID_RESPONSE);
            } else {
                subscription.quota = quota;
                callback.accept(new Result<>(subscription, null));
            }
        }, cause -> fail(callback, VoucherApi.readFailure(cause)));
    }

    private static <T> void fail(Consumer<Result<T>> callback, Error error) {
        callback.accept(new Result<>(null, error));
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

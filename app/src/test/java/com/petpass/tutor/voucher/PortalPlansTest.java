package com.petpass.tutor.voucher;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static com.petpass.tutor.voucher.VoucherResult.Error.*;
import static org.junit.Assert.*;

public class PortalPlansTest {
    private static final String ME = "{\"papel\":\"TUTOR\",\"status\":\"ATIVO\","
            + "\"termosAceitos\":\"1\",\"termosVigentes\":\"1\"}";
    private static final String ACTIVE = "{\"id\":\"1d6c45e2-e712-4f00-9be6-a5d2f274c3cd\","
            + "\"planoCodigo\":\"GOLD\",\"status\":\"ATIVA\",\"inicio\":\"2026-12-01\","
            + "\"fim\":null,\"precoMensal\":99.90,\"vouchersMes\":4}";
    private static final String UNIT_ID = "1d6c45e2-e712-4f00-9be6-a5d2f274c3ce";
    private static final String UNIT = "{\"id\":\"" + UNIT_ID + "\",\"nome\":\"Loja Centro\","
            + "\"endereco\":\"Rua A, 20\",\"bairro\":\"Centro\",\"cidade\":\"São Paulo\","
            + "\"uf\":\"SP\",\"cep\":\"01000-000\",\"telefone\":\"1130001000\"}";
    private static final String PENDING = ACTIVE.substring(0, ACTIVE.length() - 1)
            .replace("\"ATIVA\"", "\"AGUARDANDO_ATIVACAO\"").replace("99.90", "null")
            + ",\"unidade\":" + UNIT + "}";
    private MockWebServer server;
    private PortalPlans plans;

    @Before public void start() throws IOException {
        server = new MockWebServer();
        server.start();
        plans = new PortalPlans(new VoucherApi(server.url("/").toString(),
                (success, failure) -> success.accept("test-token")));
    }

    @After public void stop() throws IOException {
        server.shutdown();
    }

    @Test public void catalogUsesServerNamesServicesAndLimits() throws Exception {
        respond(200, "[{\"codigo\":\"GOLD\",\"nome\":\"Pet Ouro\",\"precoMensal\":99.90,"
                + "\"vouchersMes\":4,\"descontoPct\":10,\"servicos\":[{\"codigo\":\"BANHO\",\"nome\":\"Banho\"}]}]");
        BlockingQueue<PortalPlans.Result<List<PortalPlans.Plan>>> results = new LinkedBlockingQueue<>();
        plans.catalog(results::add);
        PortalPlans.Plan plan = take(results).value.get(0);
        assertEquals("Pet Ouro", plan.nome);
        assertEquals("Banho", plan.servicos.get(0).nome);
        assertEquals(Integer.valueOf(4), plan.vouchersMes);
        request("/v1/planos", null);
    }

    @Test public void activeSubscriptionUsesRemainingQuotaFromServer() throws Exception {
        respond(200, ME);
        respond(200, ACTIVE);
        respond(200, "{\"planoCodigo\":\"GOLD\",\"mesReferencia\":\"2026-12-01\","
                + "\"total\":4,\"usadas\":3,\"restantes\":1,\"servicosIncluidos\":[\"BANHO\"]}");
        PortalPlans.Subscription subscription = current().value;
        assertTrue(subscription.active());
        assertEquals("GOLD", subscription.planoCodigo);
        assertEquals(Long.valueOf(1), subscription.quota.restantes);
        request("/v1/me", "Bearer test-token");
        request("/v1/tutor/assinatura", "Bearer test-token");
        request("/v1/tutor/cotas", "Bearer test-token");
    }

    @Test public void noSubscriptionDoesNotFetchQuota() throws Exception {
        respond(200, ME);
        respond(404, "{\"status\":404,\"code\":\"SUBSCRIPTION_REQUIRED\"}");
        PortalPlans.Result<PortalPlans.Subscription> result = current();
        assertNull(result.error);
        assertFalse(result.value.active());
        assertNull(result.value.quota);
        assertEquals(2, server.getRequestCount());
    }

    @Test public void legacyPendingSubscriptionDoesNotAppearActive() throws Exception {
        respond(200, ME);
        respond(200, ACTIVE.replace("\"ATIVA\"", "\"AGUARDANDO_PAGAMENTO\""));
        PortalPlans.Subscription subscription = current().value;
        assertFalse(subscription.active());
        assertNull(subscription.quota);
        assertEquals(2, server.getRequestCount());
    }

    @Test public void missingProfileAndUnacceptedTermsStopBeforeFetchingSubscription() throws Exception {
        respond(404, "");
        assertEquals(REGISTRATION_REQUIRED, current().error);
        respond(200, ME.replace("\"termosAceitos\":\"1\"", "\"termosAceitos\":null"));
        assertEquals(TERMS_REQUIRED, current().error);
        assertEquals(2, server.getRequestCount());
    }

    @Test public void expiredSessionAndNetworkFailureDoNotLookLikeNoSubscription() throws Exception {
        respond(200, ME);
        respond(401, "");
        assertEquals(SESSION_EXPIRED, current().error);
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
        assertEquals(NETWORK_ERROR, current().error);
    }

    @Test public void onlyListsApprovedUnitsFromTheEnrollmentRoute() throws Exception {
        respond(200, ME);
        respond(200, "{\"itens\":[" + UNIT + "],\"page\":0,\"size\":20,\"total\":21,\"totalPaginas\":2}");
        BlockingQueue<PortalPlans.Result<PortalPlans.UnitsPage>> results = new LinkedBlockingQueue<>();
        plans.units(0, results::add);
        PortalPlans.UnitsPage page = take(results).value;
        assertEquals("Loja Centro", page.itens.get(0).nome);
        assertEquals("Rua A, 20", page.itens.get(0).endereco);
        assertEquals("1130001000", page.itens.get(0).telefone);
        assertTrue(page.hasNext());
        request("/v1/me", "Bearer test-token");
        request("/v1/tutor/adesoes/lojas?page=0&size=20", "Bearer test-token");
    }

    @Test public void emptyApprovedUnitsDoNotLookLikeAnError() throws Exception {
        respond(200, ME);
        respond(200, "{\"itens\":[],\"page\":0,\"size\":20,\"total\":0,\"totalPaginas\":0}");
        BlockingQueue<PortalPlans.Result<PortalPlans.UnitsPage>> results = new LinkedBlockingQueue<>();
        plans.units(0, results::add);
        PortalPlans.Result<PortalPlans.UnitsPage> result = take(results);
        assertNull(result.error);
        assertTrue(result.value.itens.isEmpty());
        assertFalse(result.value.hasNext());
    }

    @Test public void enrollmentPostsOneRequestAndReadsPendingStatus() throws Exception {
        respond(200, ME);
        server.enqueue(new MockResponse().setResponseCode(201).setBody(PENDING)
                .setBodyDelay(300, TimeUnit.MILLISECONDS));
        respond(200, PENDING);
        BlockingQueue<PortalPlans.Result<PortalPlans.Subscription>> results = new LinkedBlockingQueue<>();
        plans.enroll("GOLD", UNIT_ID, results::add);
        plans.enroll("GOLD", UNIT_ID, results::add);

        PortalPlans.Subscription status = take(results).value;
        assertTrue(status.pending());
        assertFalse(status.active());
        assertEquals("Loja Centro", status.unidade.nome);
        assertNull(status.quota);
        request("/v1/me", "Bearer test-token");
        RecordedRequest post = server.takeRequest(1, TimeUnit.SECONDS);
        assertNotNull(post);
        assertEquals("POST", post.getMethod());
        assertEquals("/v1/tutor/adesoes", post.getPath());
        assertEquals("Bearer test-token", post.getHeader("Authorization"));
        assertEquals("{\"planoCodigo\":\"GOLD\",\"lojaId\":\"" + UNIT_ID + "\"}", post.getBody().readUtf8());
        request("/v1/tutor/assinatura", "Bearer test-token");
        assertEquals(3, server.getRequestCount());
        assertTrue(results.isEmpty());
    }

    @Test public void lostEnrollmentResponseChecksStatusWithoutRepeatingPost() throws Exception {
        respond(200, ME);
        server.enqueue(new MockResponse().setResponseCode(503).setHeader("Retry-After", "0"));
        respond(200, PENDING);
        BlockingQueue<PortalPlans.Result<PortalPlans.Subscription>> results = new LinkedBlockingQueue<>();
        plans.enroll("GOLD", UNIT_ID, results::add);
        assertTrue(take(results).value.pending());
        assertEquals(3, server.getRequestCount());
    }

    @Test public void refreshingPendingEnrollmentFindsActivatedPlanAndQuota() throws Exception {
        respond(200, ME);
        respond(200, PENDING);
        assertTrue(current().value.pending());

        respond(200, ME);
        respond(200, PENDING.replace("AGUARDANDO_ATIVACAO", "ATIVA"));
        respond(200, "{\"planoCodigo\":\"GOLD\",\"mesReferencia\":\"2026-12-01\","
                + "\"total\":4,\"usadas\":0,\"restantes\":4,\"servicosIncluidos\":[\"BANHO\"]}");
        PortalPlans.Subscription confirmed = current().value;
        assertTrue(confirmed.active());
        assertEquals("Loja Centro", confirmed.unidade.nome);
        assertEquals(Long.valueOf(4), confirmed.quota.restantes);
    }

    @Test public void portalOnlyLoginChecksTutorWithoutRequiringASubscription() throws Exception {
        respond(200, ME);
        respond(404, "");
        BlockingQueue<PortalPlans.Result<Boolean>> results = new LinkedBlockingQueue<>();
        plans.checkTutor(results::add);
        assertEquals(Boolean.TRUE, take(results).value);
        plans.checkTutor(results::add);
        assertEquals(REGISTRATION_REQUIRED, take(results).error);
        request("/v1/me", "Bearer test-token");
        request("/v1/me", "Bearer test-token");
        assertEquals(2, server.getRequestCount());
    }

    private PortalPlans.Result<PortalPlans.Subscription> current() throws InterruptedException {
        BlockingQueue<PortalPlans.Result<PortalPlans.Subscription>> results = new LinkedBlockingQueue<>();
        plans.current(results::add);
        return take(results);
    }

    private static <T> T take(BlockingQueue<T> results) throws InterruptedException {
        T result = results.poll(5, TimeUnit.SECONDS);
        assertNotNull(result);
        return result;
    }

    private void respond(int status, String body) {
        server.enqueue(new MockResponse().setResponseCode(status)
                .setHeader("Content-Type", "application/json").setBody(body));
    }

    private void request(String path, String authorization) throws InterruptedException {
        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("GET", request.getMethod());
        assertEquals(path, request.getPath());
        assertEquals(authorization, request.getHeader("Authorization"));
    }
}

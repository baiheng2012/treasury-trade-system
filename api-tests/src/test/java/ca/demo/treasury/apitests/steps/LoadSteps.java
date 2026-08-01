package ca.demo.treasury.apitests.steps;

import static org.assertj.core.api.Assertions.assertThat;

import ca.demo.treasury.apitests.client.TradeApiClient;
import ca.demo.treasury.apitests.client.TradeDrafts;
import ca.demo.treasury.apitests.context.TradeContext;
import ca.demo.treasury.apitests.context.TradeContext.LoadStats;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;
import java.util.stream.Collectors;

/**
 * Steps for race-condition and load scenarios. The load generator is deliberately simple
 * (thread pool + percentile statistics) so its behaviour is easy to explain.
 */
public class LoadSteps {

    /** Requests sent before measuring starts: JIT compilation, class loading, connection pool. */
    private static final int WARM_UP_CYCLES = 20;
    private static final int TIMEOUT_SECONDS = 120;

    private final TradeContext trade;
    private final TradeApiClient client = new TradeApiClient();

    public LoadSteps(TradeContext trade) {
        this.trade = trade;
    }

    // ---------- concurrency ----------

    @When("{int} users try to move the trade to {word} at the same moment")
    public void concurrentTransitions(int users, String target) {
        String ref = trade.tradeRef();
        trade.setConcurrentResponses(runSimultaneously(users,
                i -> client.transition(ref, target, "user" + i, "race " + i)));
    }

    @When("{int} users try to create the trade at the same moment")
    public void concurrentCreates(int users) {
        Map<String, Object> body = new LinkedHashMap<>(trade.draft());
        trade.setConcurrentResponses(runSimultaneously(users,
                i -> client.createTrade(body, "user" + i)));
    }

    @Then("exactly {int} request(s) succeeded")
    public void exactlySucceeded(int expected) {
        List<Response> responses = trade.concurrentResponses();
        System.out.println("Concurrent outcome: " + describe(responses));
        long succeeded = responses.stream().filter(LoadSteps::isSuccess).count();
        assertThat(succeeded).as("successful requests; %s", describe(responses)).isEqualTo(expected);
    }

    @Then("all other requests were rejected with status {int}")
    public void othersRejected(int expectedStatus) {
        List<Response> rejected = trade.concurrentResponses().stream()
                .filter(r -> !isSuccess(r)).toList();
        assertThat(rejected).isNotEmpty();
        assertThat(rejected).as("rejected requests; %s", describe(trade.concurrentResponses()))
                .allMatch(r -> r.statusCode() == expectedStatus);
    }

    /**
     * Runs the action on {@code users} threads that all start at the same instant.
     * Every thread first waits at a starting gate; the main thread opens it once all are ready.
     */
    private static List<Response> runSimultaneously(int users, IntFunction<Response> action) {
        ExecutorService pool = Executors.newFixedThreadPool(users);
        CountDownLatch allReady = new CountDownLatch(users);
        CountDownLatch startSignal = new CountDownLatch(1);
        try {
            List<Future<Response>> futures = new ArrayList<>();
            for (int i = 0; i < users; i++) {
                final int userIndex = i;
                Callable<Response> task = () -> {
                    allReady.countDown();
                    startSignal.await();
                    return action.apply(userIndex);
                };
                futures.add(pool.submit(task));
            }
            allReady.await();
            startSignal.countDown();
            List<Response> responses = new ArrayList<>();
            for (Future<Response> future : futures) {
                responses.add(future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            }
            return responses;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while running concurrent requests", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Concurrent request failed", e);
        } finally {
            pool.shutdownNow();
        }
    }

    private static boolean isSuccess(Response response) {
        return response.statusCode() / 100 == 2;
    }

    /** Summary such as: status counts {200=1, 409=7}, rejection reasons [...]. */
    private static String describe(List<Response> responses) {
        Map<Integer, Long> counts = responses.stream().collect(
                Collectors.groupingBy(Response::statusCode, TreeMap::new, Collectors.counting()));
        Set<String> reasons = responses.stream().filter(r -> !isSuccess(r))
                .map(LoadSteps::errorMessage).collect(Collectors.toCollection(TreeSet::new));
        return "status counts " + counts + ", rejection reasons " + reasons;
    }

    private static String errorMessage(Response response) {
        try {
            String message = response.jsonPath().getString("message");
            return message == null ? "<no message>" : message;
        } catch (RuntimeException e) {
            return "<non-JSON body>";
        }
    }

    // ---------- load ----------

    @When("I run {int} create-and-read cycles with {int} parallel users")
    public void runLoad(int cycles, int users) {
        runCycles(WARM_UP_CYCLES, users); // results discarded
        LoadStats stats = runCycles(cycles, users);
        trade.setLoadStats(stats);

        double throughput = stats.requests() * 1000.0 / Math.max(1, stats.elapsedMs());
        System.out.printf("Load result: %d requests in %d ms (%.1f req/s), failures=%d, "
                        + "p50=%d ms, p95=%d ms, max=%d ms%n",
                stats.requests(), stats.elapsedMs(), throughput, stats.failures(),
                percentile(stats.latenciesMs(), 50), percentile(stats.latenciesMs(), 95),
                percentile(stats.latenciesMs(), 100));
    }

    @Then("all load requests succeeded")
    public void allLoadRequestsSucceeded() {
        LoadStats stats = trade.loadStats();
        assertThat(stats.failures()).as("failed requests out of %d", stats.requests()).isZero();
    }

    @Then("the 95th percentile response time is under {int} milliseconds")
    public void p95Under(int maxMillis) {
        LoadStats stats = trade.loadStats();
        assertThat(percentile(stats.latenciesMs(), 95)).isLessThan((long) maxMillis);
    }

    /** Runs {@code cycles} create-then-read cycles on a pool of {@code users} threads. */
    private LoadStats runCycles(int cycles, int users) {
        ExecutorService pool = Executors.newFixedThreadPool(users);
        Queue<Long> latencies = new ConcurrentLinkedQueue<>();
        AtomicInteger failures = new AtomicInteger();
        long startNanos = System.nanoTime();
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < cycles; i++) {
                futures.add(pool.submit(() -> oneCycle(latencies, failures)));
            }
            for (Future<?> future : futures) {
                future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted during load run", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Load run failed", e);
        } finally {
            pool.shutdownNow();
        }
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
        return new LoadStats(new ArrayList<>(latencies), failures.get(), elapsedMs);
    }

    /** One virtual user action: create a trade, then read it back. Each request's latency is recorded. */
    private void oneCycle(Queue<Long> latencies, AtomicInteger failures) {
        Map<String, Object> body = TradeDrafts.draft("PERF-", "T_BILL",
                new BigDecimal("1000000.00"), new BigDecimal("2.75"), 0, 90);
        Response created = client.createTrade(body, "load-user");
        latencies.add(created.time());
        if (created.statusCode() != 201) {
            failures.incrementAndGet();
            return;
        }
        Response read = client.getTrade((String) body.get("tradeRef"));
        latencies.add(read.time());
        if (read.statusCode() != 200) {
            failures.incrementAndGet();
        }
    }

    /** Nearest-rank percentile: the smallest value that at least p% of the values are less than or equal to. */
    static long percentile(List<Long> values, int percent) {
        assertThat(values).as("latency samples").isNotEmpty();
        List<Long> sorted = values.stream().sorted().toList();
        int index = (int) Math.ceil(percent / 100.0 * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(index, sorted.size() - 1)));
    }
}

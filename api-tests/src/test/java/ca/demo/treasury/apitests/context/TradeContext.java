package ca.demo.treasury.apitests.context;

import io.restassured.response.Response;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Per-scenario state of the trade features: the trade being built and results of parallel runs. */
public class TradeContext {

    /** Outcome of a load run. Latencies are in milliseconds. */
    public record LoadStats(List<Long> latenciesMs, int failures, long elapsedMs) {
        public int requests() {
            return latenciesMs.size();
        }
    }

    /** Request body of the trade under test; steps may modify fields before it is sent. */
    private Map<String, Object> draft = new LinkedHashMap<>();
    private List<Response> concurrentResponses = List.of();
    private LoadStats loadStats;

    public Map<String, Object> draft() {
        return draft;
    }

    public void setDraft(Map<String, Object> draft) {
        this.draft = draft;
    }

    public String tradeRef() {
        return (String) draft.get("tradeRef");
    }

    public List<Response> concurrentResponses() {
        return concurrentResponses;
    }

    public void setConcurrentResponses(List<Response> concurrentResponses) {
        this.concurrentResponses = concurrentResponses;
    }

    public LoadStats loadStats() {
        if (loadStats == null) {
            throw new IllegalStateException("No load run yet: a 'When' step must run first");
        }
        return loadStats;
    }

    public void setLoadStats(LoadStats loadStats) {
        this.loadStats = loadStats;
    }
}

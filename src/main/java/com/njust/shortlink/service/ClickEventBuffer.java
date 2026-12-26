package com.njust.shortlink.service;

import com.njust.shortlink.dto.ClickEvent;
import com.njust.shortlink.mapper.ClickBatchMapper;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 高频重定向的写入缓冲：请求线程只入队，后台定时批量落库，队列满时丢弃旁路事件而不阻塞跳转。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "short-link.click-buffer.enabled", havingValue = "true", matchIfMissing = true)
public class ClickEventBuffer {
    private final BlockingQueue<ClickEvent> queue;
    private final ClickBatchMapper batchMapper;
    private final int batchSize;
    private final long shutdownTimeoutMs;
    private final AtomicLong accepted = new AtomicLong();
    private final AtomicLong dropped = new AtomicLong();
    private final AtomicLong persisted = new AtomicLong();

    public ClickEventBuffer(ClickBatchMapper batchMapper,
                            @Value("${short-link.click-buffer.capacity:50000}") int capacity,
                            @Value("${short-link.click-buffer.batch-size:500}") int batchSize,
                            @Value("${short-link.click-buffer.shutdown-timeout-ms:5000}") long shutdownTimeoutMs) {
        this.batchMapper = batchMapper;
        this.queue = new ArrayBlockingQueue<>(Math.max(capacity, 1));
        this.batchSize = Math.max(batchSize, 1);
        this.shutdownTimeoutMs = Math.max(shutdownTimeoutMs, 0);
    }

    public boolean record(ClickEvent event) {
        if (queue.offer(event)) {
            accepted.incrementAndGet();
            return true;
        }
        dropped.incrementAndGet();
        return false;
    }

    @Scheduled(fixedDelayString = "${short-link.click-buffer.flush-interval-ms:200}")
    public synchronized void flush() {
        while (true) {
            List<ClickEvent> batch = new ArrayList<>(batchSize);
            queue.drainTo(batch, batchSize);
            if (batch.isEmpty()) {
                return;
            }
            try {
                batchMapper.insertBatch(batch);
                persisted.addAndGet(batch.size());
            } catch (RuntimeException exception) {
                if (exception instanceof DataIntegrityViolationException) {
                    // A link may be purged while its visits are still buffered. Retrying the
                    // whole batch would then fail forever and block every later event.
                    if (persistIndividually(batch)) {
                        if (batch.size() < batchSize) {
                            return;
                        }
                        continue;
                    }
                    return;
                }
                requeue(batch);
                log.warn("Failed to persist {} buffered visits; they will be retried: {}",
                        batch.size(), exception.getMessage());
                return;
            }
            if (batch.size() < batchSize) {
                return;
            }
        }
    }

    /**
     * Isolates a bad event after a batch integrity failure. If a later error is transient,
     * the failed event and everything after it are put back for the next scheduled flush.
     */
    private boolean persistIndividually(List<ClickEvent> batch) {
        for (int index = 0; index < batch.size(); index++) {
            ClickEvent event = batch.get(index);
            try {
                batchMapper.insertBatch(List.of(event));
                persisted.incrementAndGet();
            } catch (DataIntegrityViolationException invalidEvent) {
                dropped.incrementAndGet();
                log.warn("Discarding one buffered visit that no longer has a link (linkId={}): {}",
                        event.linkId(), invalidEvent.getMessage());
            } catch (RuntimeException transientFailure) {
                requeue(batch.subList(index, batch.size()));
                log.warn("Failed to persist {} buffered visits individually; they will be retried: {}",
                        batch.size() - index, transientFailure.getMessage());
                return false;
            }
        }
        return true;
    }

    private void requeue(List<ClickEvent> events) {
        for (ClickEvent event : events) {
            if (!queue.offer(event)) {
                dropped.incrementAndGet();
            }
        }
    }

    @PreDestroy
    public void shutdown() {
        long deadline = System.currentTimeMillis() + shutdownTimeoutMs;
        while (!queue.isEmpty() && System.currentTimeMillis() < deadline) {
            flush();
            if (!queue.isEmpty()) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        if (!queue.isEmpty()) {
            log.warn("Click buffer shutdown timed out with {} events still queued", queue.size());
        }
    }

    public long getAccepted() {
        return accepted.get();
    }

    public long getDropped() {
        return dropped.get();
    }

    public long getPersisted() {
        return persisted.get();
    }

    public int getQueued() {
        return queue.size();
    }
}

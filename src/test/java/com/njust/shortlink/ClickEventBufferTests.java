package com.njust.shortlink;

import com.njust.shortlink.dto.ClickEvent;
import com.njust.shortlink.mapper.ClickBatchMapper;
import com.njust.shortlink.service.ClickEventBuffer;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClickEventBufferTests {

    private ClickEvent event(long linkId) {
        return new ClickEvent(linkId, LocalDateTime.now(), null, "test-agent", "hash",
                "桌面", "Chrome", "Windows", "直接访问");
    }

    @Test
    void integrityFailureIsIsolatedWithoutBlockingLaterVisits() {
        ClickBatchMapper mapper = mock(ClickBatchMapper.class);
        when(mapper.insertBatch(anyList())).thenAnswer(invocation -> {
            List<ClickEvent> events = invocation.getArgument(0);
            if (events.size() > 1 || events.get(0).linkId() == 404L) {
                throw new DataIntegrityViolationException("foreign key violation");
            }
            return events.size();
        });
        ClickEventBuffer buffer = new ClickEventBuffer(mapper, 10, 10, 100);
        buffer.record(event(404L));
        buffer.record(event(7L));
        buffer.record(event(8L));

        buffer.flush();

        assertEquals(2, buffer.getPersisted());
        assertEquals(1, buffer.getDropped());
        assertEquals(0, buffer.getQueued());
        buffer.record(event(9L));
        buffer.flush();
        assertEquals(3, buffer.getPersisted());
    }

    @Test
    void transientFailureKeepsBatchForNextFlush() {
        ClickBatchMapper mapper = mock(ClickBatchMapper.class);
        doThrow(new IllegalStateException("database unavailable"))
                .when(mapper).insertBatch(anyList());
        ClickEventBuffer buffer = new ClickEventBuffer(mapper, 10, 10, 100);
        buffer.record(event(1L));
        buffer.record(event(2L));

        buffer.flush();
        assertEquals(0, buffer.getPersisted());
        assertEquals(2, buffer.getQueued());

        doAnswer(invocation -> ((List<?>) invocation.getArgument(0)).size())
                .when(mapper).insertBatch(anyList());
        buffer.flush();
        assertEquals(2, buffer.getPersisted());
        assertEquals(0, buffer.getQueued());
    }
}

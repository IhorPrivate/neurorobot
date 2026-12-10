package ua.nure.neurorobot.realtime.service;

import org.springframework.stereotype.Service;

/**
 * Skeleton stand-in for {@link RealtimePublisher} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/04-realtime} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubRealtimePublisher implements RealtimePublisher {

    @Override
    public void publishAfterCommit(RealtimeMessage message) {
        throw new UnsupportedOperationException("RealtimePublisher.publishAfterCommit is not implemented yet (feature/04-realtime)");
    }

    @Override
    public void publishCoalesced(String key, long windowMs, RealtimeMessage message) {
        throw new UnsupportedOperationException("RealtimePublisher.publishCoalesced is not implemented yet (feature/04-realtime)");
    }

    @Override
    public void disconnect(String principalName) {
        throw new UnsupportedOperationException("RealtimePublisher.disconnect is not implemented yet (feature/04-realtime)");
    }
}

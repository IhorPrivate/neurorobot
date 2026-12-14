package ua.nure.neurorobot.training;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import ua.nure.neurorobot.ai.LearningAlgorithm;
import ua.nure.neurorobot.training.config.TrainingProperties;
import ua.nure.neurorobot.training.service.TrainingQuery;
import ua.nure.neurorobot.training.service.TrainingService;
import ua.nure.neurorobot.training.service.TrainingWorkerPool;

/** Row I24: the start-up wiring of the module. */
class TrainingWiringIT extends AbstractTrainingIT {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private TrainingWorkerPool pool;

    @Autowired
    private TrainingProperties properties;

    // red when a stub bean of training stays in the context, a second algorithm is registered or the pool is oversized
    @Test
    @DisplayName("I24 one LearningAlgorithm bean (dqn-simple), min(2, cores) platform workers, no stub bean of training")
    void I24_wiring() throws Exception {
        Map<String, LearningAlgorithm> algorithms = context.getBeansOfType(LearningAlgorithm.class);
        assertThat(algorithms).hasSize(1);
        assertThat(algorithms.values().iterator().next().key()).isEqualTo("dqn-simple");

        assertThat(properties.workers()).isEqualTo(2);
        assertThat(pool.workers()).isEqualTo(Math.min(2, Runtime.getRuntime().availableProcessors()));
        for (Class<?> type : new Class<?>[] {TrainingService.class, TrainingQuery.class}) {
            Map<String, ?> beans = context.getBeansOfType(type);
            assertThat(beans).as(type.getSimpleName()).hasSize(1);
            assertThat(beans.values().iterator().next().getClass().getSimpleName()).doesNotContain("Stub");
        }

        // after one job, every live worker thread is a platform thread of the pool
        Sess session = newSession();
        Player player = join(session, "Ada");
        start(session);
        UUID jobId = startJobId(player, DEMO, EXPLORER);
        awaitStatus(jobId, "COMPLETED");
        // other cached contexts keep workers of their own alive, so only the executor of this context's pool is counted
        java.util.concurrent.ThreadPoolExecutor executor = (java.util.concurrent.ThreadPoolExecutor)
                org.springframework.test.util.ReflectionTestUtils.getField(pool, "executor");
        assertThat(executor).isNotNull();
        assertThat(executor.getPoolSize()).isBetween(1, pool.workers());
        assertThat(executor.getMaximumPoolSize()).isEqualTo(pool.workers());
        Thread fromFactory = executor.getThreadFactory().newThread(() -> { });
        assertThat(fromFactory.isVirtual()).isFalse();
        assertThat(fromFactory.getName()).startsWith("training-worker-");
        assertThat(Thread.getAllStackTraces().keySet().stream().filter(t -> t.getName().startsWith("training-worker-"))
                .noneMatch(Thread::isVirtual)).isTrue();
    }
}

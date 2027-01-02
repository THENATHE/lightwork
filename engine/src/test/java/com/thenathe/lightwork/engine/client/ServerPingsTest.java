package com.thenathe.lightwork.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ServerPingsTest {
    @Test
    void waitingServersAreAskedAsSoonAsItIsTurnedOn() throws InterruptedException {
        ScheduledThreadPoolExecutor pinger = new ScheduledThreadPoolExecutor(5);
        ServerPings.made(pinger);
        assertEquals(5, pinger.getCorePoolSize());

        CountDownLatch asked = new CountDownLatch(20);
        CountDownLatch answer = new CountDownLatch(1);
        for (int server = 0; server < 20; server++) {
            pinger.submit(() -> {
                asked.countDown();
                return answer.await(20, TimeUnit.SECONDS);
            });
        }
        ServerPings.setOn(true);
        assertTrue(asked.await(20, TimeUnit.SECONDS), "all of them are asked although none has answered");

        ServerPings.setOn(false);
        answer.countDown();
        assertEquals(5, pinger.getCorePoolSize());
        pinger.shutdown();
        assertTrue(pinger.awaitTermination(20, TimeUnit.SECONDS), "what was asked is not cut off");
        assertEquals(20, pinger.getCompletedTaskCount());
    }
}

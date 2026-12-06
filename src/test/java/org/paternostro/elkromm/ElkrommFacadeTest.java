package org.paternostro.elkromm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.net.UnknownHostException;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.paternostro.elkromm.ElkrommFacade.Status;
import org.paternostro.elkromm.emulator.ClientConnection;
import org.paternostro.elkromm.emulator.Config;
import org.paternostro.elkromm.emulator.Model;
import org.paternostro.mock.ipc.Channel;
import org.paternostro.mock.ipc.EndpointFactory;

/**
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class ElkrommFacadeTest {
    private ClientConnection server;
    private ElkrommFacade    facade;

    // Every test gets its own pipes, emulator and facade: once disconnected, a facade cannot be reconnected
    @Before
    public void initTest() throws UnknownHostException, IOException
    {
        Channel c2s = new Channel();
        Channel s2c = new Channel();
        
        server = new ClientConnection(EndpointFactory.getFactory().getPipeEndpoint(s2c, c2s), new Model());
        server.start();

        ElkrommFactory factory = ElkrommFactory.getFactory();

        assertNotNull(factory);

        facade = factory.getElkrommFacade(EndpointFactory.getFactory().getPipeEndpoint(c2s, s2c), Config.getInstance().getPlantCode());

        assertNotNull(facade);
        assertEquals(facade.getStatus(), Status.ST_DISCONNECTED);
    }
    
    @Test
    public void testFacade() throws Exception {
        try {
            facade.ping();
            fail("Should not ping, as it isn't connected");
        } catch (IllegalStateException e) {
            // Wrong status (not connected)
        }

        facade.connect();

        try {
            facade.ping();
            fail("Should not ping, as it isn't logged in");
        } catch (IllegalStateException e) {
            // Wrong status (not logged in)
        }

        facade.login(Config.getInstance().getPlantCode(), Config.getInstance().getTechnicalCode());

        facade.logout();

        facade.disconnect();
    }

    @Test
    public void testStatus() throws Exception {
        try {
            facade.getSystemStatus();
            fail("Should not retrieve system status, as it isn't connected");
        } catch (IllegalStateException e) {
            // Wrong status (not connected)
        }

        facade.connect();

        try {
            facade.getSystemStatus();
            fail("Should not retrieve system status, as it isn't logged in");
        } catch (IllegalStateException e) {
            // Wrong status (not logged in)
        }

        facade.login(Config.getInstance().getPlantCode(), Config.getInstance().getTechnicalCode());

        facade.getSystemStatus();

        facade.logout();

        try {
            facade.getSystemStatus();
            fail("Should not retrieve system status, as it isn't logged in");
        } catch (IllegalStateException e) {
            // Wrong status (not logged in)
        }

        facade.disconnect();

        try {
            facade.getSystemStatus();
            fail("Should not retrieve system status, as it isn't connected");
        } catch (IllegalStateException e) {
            // Wrong status (not connected)
        }
    }

    @Test
    public void testPing() throws Exception
    {
        facade.connect();

        facade.login(Config.getInstance().getPlantCode(), Config.getInstance().getTechnicalCode());

        facade.ping();

        facade.logout();

        facade.disconnect();
    }

    @After
    public void shutdownTest() throws ElkrommException
    {
        facade.close();
    }
}

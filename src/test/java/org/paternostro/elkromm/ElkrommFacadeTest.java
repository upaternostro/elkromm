package org.paternostro.elkromm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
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
    public void testFacade() throws UnknownHostException, IOException {
        try {
            facade.ping();
            fail("Should not ping, as it isn't connected");
        } catch (IllegalStateException e) {
            // Wrong status (not connected)
        } catch (ElkrommException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade ping error");
        }

        try {
            facade.connect();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade connect error");
        }

        try {
            facade.ping();
            fail("Should not ping, as it isn't logged in");
        } catch (IllegalStateException e) {
            // Wrong status (not logged in)
        } catch (ElkrommException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade ping error");
        }

        try {
            facade.login(Config.getInstance().getPlantCode(), Config.getInstance().getTechnicalCode());
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade login error");
        }

        try {
            facade.logout();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade logout error");
        }

        try {
            facade.disconnect();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade disconnect error");
        }
    }

    @Test
    public void testStatus() throws UnknownHostException, IOException {
        try {
            facade.getSystemStatus();
            fail("Should not retrieve system status, as it isn't connected");
        } catch (IllegalStateException e) {
            // Wrong status (not connected)
        } catch (ElkrommException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade system status error");
        }

        try {
            facade.connect();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade connect error");
        }

        try {
            facade.getSystemStatus();
            fail("Should not retrieve system status, as it isn't logged in");
        } catch (IllegalStateException e) {
            // Wrong status (not logged in)
        } catch (ElkrommException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade system status error");
        }

        try {
            facade.login(Config.getInstance().getPlantCode(), Config.getInstance().getTechnicalCode());
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade login error");
        }

        try {
            facade.getSystemStatus();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade system status error");
        }

        try {
            facade.logout();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade logout error");
        }

        try {
            facade.getSystemStatus();
            fail("Should not retrieve system status, as it isn't logged in");
        } catch (IllegalStateException e) {
            // Wrong status (not logged in)
        } catch (ElkrommException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade system status error");
        }

        try {
            facade.disconnect();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade disconnect error");
        }

        try {
            facade.getSystemStatus();
            fail("Should not retrieve system status, as it isn't connected");
        } catch (IllegalStateException e) {
            // Wrong status (not connected)
        } catch (ElkrommException e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade system status error");
        }
    }

    @Test
    public void testPing() throws UnknownHostException, IOException
    {
        try {
            facade.connect();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade connect error");
        }

        try {
            facade.login(Config.getInstance().getPlantCode(), Config.getInstance().getTechnicalCode());
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade login error");
        }

        try {
            facade.ping();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade ping error");
        }

        try {
            facade.logout();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade logout error");
        }

        try {
            facade.disconnect();
        } catch (Exception e) {
            // TODO Auto-generated catch block
            e.printStackTrace();
            fail("Facade disconnect error");
        }
    }

    @After
    public void shutdownTest() throws ElkrommException
    {
        facade.close();
    }
}

package org.paternostro.elkromm.impl;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;

import org.paternostro.elkromm.ElkrommException;
import org.paternostro.elkromm.ElkrommFacade;
import org.paternostro.elkromm.ElkrommFactory;
import org.paternostro.elkromm.ElkrommUtils;
import org.paternostro.elkromm.ElkronCommand;
import org.paternostro.elkromm.PacketQueue;
import org.paternostro.elkromm.dto.AreasAndPartitions;
import org.paternostro.elkromm.dto.C200bParameters;
import org.paternostro.elkromm.dto.Checksums;
import org.paternostro.elkromm.dto.Credential;
import org.paternostro.elkromm.dto.DayClassCommands;
import org.paternostro.elkromm.dto.EnableDisableUser;
import org.paternostro.elkromm.dto.ExcludeIncludeInput;
import org.paternostro.elkromm.dto.Expansion;
import org.paternostro.elkromm.dto.Keypad;
import org.paternostro.elkromm.dto.Login;
import org.paternostro.elkromm.dto.PSTNGSM;
import org.paternostro.elkromm.dto.ParametersEnablings;
import org.paternostro.elkromm.dto.PartitionArming;
import org.paternostro.elkromm.dto.PeripheralUnits;
import org.paternostro.elkromm.dto.PhoneNumbersSendingCodes;
import org.paternostro.elkromm.dto.PhoneParameters;
import org.paternostro.elkromm.dto.Reader;
import org.paternostro.elkromm.dto.SMSs;
import org.paternostro.elkromm.dto.SingleCredential;
import org.paternostro.elkromm.dto.SingleKeypad;
import org.paternostro.elkromm.dto.SingleSMS;
import org.paternostro.elkromm.dto.SystemStatus;
import org.paternostro.elkromm.dto.TimeProgrammer;
import org.paternostro.elkromm.packet.ElkrommPacket;
import org.paternostro.elkromm.packet.Hello;
import org.paternostro.elkromm.packet.Logout;
import org.paternostro.elkromm.packet.Send;
import org.paternostro.mock.ipc.Endpoint;
import org.paternostro.mock.ipc.EndpointFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Default {@link ElkrommFacade} implementation.
 * <p>
 * Talks to the panel (or emulator) over a {@link org.paternostro.mock.ipc.Endpoint},
 * pacing every write/read with a short delay (see {@link #setDelay(int)}) so as
 * not to overwhelm the panel's not-particularly-performant hardware.
 * Individual {@code get*}/{@code set*} methods documented on
 * {@link ElkrommFacade} are implemented here in terms of two private
 * helpers, {@link #getData(ElkronCommand)} and
 * {@link #sendCommand(ElkronCommand, byte[])}, that handle the
 * request/response framing common to every read and write command
 * respectively.
 * <p>
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class ElkrommFacadeImpl implements ElkrommFacade
{
    /** Logger for connection lifecycle and communication errors. */
    public static final Logger logger = LoggerFactory.getLogger(ElkrommFacadeImpl.class);

    private int delay;
    private Status  status;
    private PacketQueue packetQueue;
    private Map<ElkronCommand, SortedSet<ElkrommPacket>> cmdPayloads;
    private Endpoint endpoint;
    private List<Byte> bcdPlantCode;
    private InputStream is;
    private OutputStream os;

    /** Creates a new, {@link Status#ST_NOT_INITIALIZED} facade instance. */
    public ElkrommFacadeImpl()
    {
        this.delay = DEFAULT_DELAY;
        this.status = Status.ST_NOT_INITIALIZED;
        this.packetQueue = ElkrommFactory.getFactory().getPacketQueue();
        this.cmdPayloads = new HashMap<>();
    }

    @Override
    public void setDelay(int delay) throws ElkrommException
    {
        if (delay < 0) throw new ElkrommException(String.format("Illegal argument delay: %d Expected > 0", delay));

        this.delay = delay;
    }
    
    @Override
    public void init(InetAddress inetAddr, int port, int plantCode, int connectionTimeout) throws IOException
    {
        if (status != Status.ST_NOT_INITIALIZED) throw new IllegalStateException("Wrong status, expected ST_NOT_INITIALIZED but found " + status);
        
        this.endpoint = EndpointFactory.getFactory().getSocketEndpoint(inetAddr, port, connectionTimeout);
        this.status = Status.ST_DISCONNECTED;
        this.bcdPlantCode = ElkrommUtils.bcd(plantCode, 4);
    }

    @Override
    public void init(Endpoint endpoint, int plantCode)
    {
        if (status != Status.ST_NOT_INITIALIZED) throw new IllegalStateException("Wrong status, expected ST_NOT_INITIALIZED but found " + status);
        
        this.endpoint = endpoint;
        this.status = Status.ST_DISCONNECTED;
        this.bcdPlantCode = ElkrommUtils.bcd(plantCode, 4);
    }

    @Override
    public Status getStatus()
    {
        return status;
    }

    @Override
    public void connect() throws ElkrommException
    {
        if (status == Status.ST_NOT_INITIALIZED) throw new IllegalStateException("Wrong status, expected not ST_NOT_INITIALIZED");
        if (status == Status.ST_LOGGED_IN) logout();
        if (status != Status.ST_DISCONNECTED) return;

        try {
            endpoint.connect();
            is = endpoint.getInputStream();
            os = endpoint.getOutputStream();
            status = Status.ST_CONNECTED;
        } catch (IOException e) {
            logger.error("Communication error", e);
            throw new ElkrommException("Communication error", e);
        }
    }

    @Override
    public void disconnect() throws ElkrommException
    {
        if (status == Status.ST_NOT_INITIALIZED || status == Status.ST_LOGGED_IN) throw new IllegalStateException("Wrong status, expected ST_DISCONNECTED or ST_CONNECTED but found " + status);
        if (status == Status.ST_DISCONNECTED) return;

        closeEndpoint();
    }

    @Override
    public void close() throws ElkrommException
    {
        if (status == Status.ST_NOT_INITIALIZED) return;

        boolean loggedOut = false;

        try {
            if (status == Status.ST_LOGGED_IN) logout();
            loggedOut = true;
        } finally {
            // Forced teardown: the endpoint is closed even if logout failed
            try {
                closeEndpoint();
            } catch (ElkrommException e) {
                // If logout failed, that is the primary failure: do not mask it
                if (loggedOut) throw e;
            }
        }
    }

    private void closeEndpoint() throws ElkrommException
    {
        try {
            status = Status.ST_DISCONNECTED;
            // os.close();
            // is.close();
            endpoint.close();
        } catch (IOException e) {
            logger.error("Communication error", e);
            throw new ElkrommException("Communication error", e);
        }
    }

    @Override
    public void login(int plantCode, int technicalCode) throws ElkrommException
    {
        if (status == Status.ST_LOGGED_IN) return;
        if (status != Status.ST_CONNECTED) throw new IllegalStateException("Wrong status, expected ST_LOGGED_IN or ST_CONNECTED but found " + status);

        try {
            Thread.sleep(delay);
            new Hello(bcdPlantCode.get(0), bcdPlantCode.get(1)).serialize(os);
            Thread.sleep(delay);
            if (is.read() != BYTE_ACK) throw new ElkrommException("No ACK received");
            
            Thread.sleep(delay);
            new org.paternostro.elkromm.packet.Login(bcdPlantCode.get(0), bcdPlantCode.get(1), new Login(plantCode, technicalCode)).serialize(os);
            Thread.sleep(delay);
            if (is.read() != BYTE_ACK) throw new ElkrommException("No ACK received");

            status = Status.ST_LOGGED_IN;

            ping();
        } catch (SocketTimeoutException e) {
            logger.error("Timeout error", e);
            status = Status.ST_TIMED_OUT;
            throw new ElkrommException("Timeout error", e);
        } catch (IOException e) {
            logger.error("Communication error", e);
            throw new ElkrommException("Communication error", e);
        } catch (InterruptedException e) {
            logger.error("Interruption error", e);
            throw new ElkrommException("Interruption error", e);
        }
    }

    @Override
    public void ping() throws ElkrommException
    {
        if (status != Status.ST_LOGGED_IN) throw new IllegalStateException("Wrong status, expected ST_LOGGED_IN but found " + status);

        try {
            Thread.sleep(delay);
            new Send(bcdPlantCode.get(0), bcdPlantCode.get(1)).serialize(os);
            Thread.sleep(delay);
            if (is.read() != BYTE_SYN) throw new ElkrommException("No SYN received");
        } catch (SocketTimeoutException e) {
            logger.error("Timeout error", e);
            status = Status.ST_TIMED_OUT;
            throw new ElkrommException("Timeout error", e);
        } catch (IOException e) {
            logger.error("Communication error", e);
            throw new ElkrommException("Communication error", e);
        } catch (InterruptedException e) {
            logger.error("Interruption error", e);
            throw new ElkrommException("Interruption error", e);
        }
    }

    @Override
    public AreasAndPartitions getAreasAndPartitions() throws ElkrommException
    {
        byte[]  data = getData(ElkronCommand.PARTITIONS_AND_AREAS);

        return ElkrommFactory.getFactory().getAreasAndPartitionsSerializer().deserialize(data);
    }

    @Override
    public SystemStatus getSystemStatus() throws ElkrommException
    {
        byte[]  data = getData(ElkronCommand.SYSTEM_STATUS);

        return ElkrommFactory.getFactory().getSystemStatusSerializer().deserialize(data);
    }

    @Override
    public void armDisarmPartition(Partition partition, boolean arm) throws ElkrommException
    {
        PartitionArming pa = new PartitionArming(partition.getValue(), arm ? partition.getValue() : 0x00);
        byte[]          data = ElkrommFactory.getFactory().getPartitionArmingSerializer().serialize(pa);

        sendCommand(ElkronCommand.ARM_DISARM_PARTITION, data);
    }

    @Override
    public void armDisarmPartitions(byte partitions, byte armingMask) throws ElkrommException
    {
        PartitionArming pa = new PartitionArming(partitions, armingMask);
        byte[]          data = ElkrommFactory.getFactory().getPartitionArmingSerializer().serialize(pa);

        sendCommand(ElkronCommand.ARM_DISARM_PARTITION, data);
    }

    /**
     * Sends a write-style command: enqueues {@code data} as one or more
     * framed packets via {@link PacketQueue#enqueuePayload}, then writes,
     * paces and acknowledges (SYN) each one in turn, {@link #ping()}-ing
     * after each so as not to overwhelm the panel's hardware.
     *
     * @param command the command to send
     * @param data the full payload to frame and send
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if a communication or threading error occurs, or if the panel does not reply with SYN
     */
    private void sendCommand(ElkronCommand command, byte[] data) throws ElkrommException
    {
        if (status != Status.ST_LOGGED_IN) throw new IllegalStateException("Wrong status, expected ST_LOGGED_IN but found " + status);

        try {
            packetQueue.enqueuePayload(command, bcdPlantCode.get(0), bcdPlantCode.get(1), data);

            while (!packetQueue.isEmpty()) {
                Thread.sleep(delay);
                packetQueue.remove().serialize(os);
                Thread.sleep(delay);
                if (is.read() != BYTE_SYN) throw new ElkrommException("No SYN received");

                ping();
            }
        } catch (SocketTimeoutException e) {
            logger.error("Timeout error", e);
            status = Status.ST_TIMED_OUT;
            throw new ElkrommException("Timeout error", e);
        } catch (IOException e) {
            logger.error("Communication error", e);
            throw new ElkrommException("Communication error", e);
        } catch (InterruptedException e) {
            logger.error("Interruption error", e);
            throw new ElkrommException("Interruption error", e);
        }
    }

    @Override
    public byte[] getRawInputStatus() throws ElkrommException
    {
        return getData(ElkronCommand.INPUT_STATUS);
    }

    @Override
    public Map<InputStatus,List<Integer>> getInputStatus() throws ElkrommException
    {
        Map<InputStatus,List<Integer>>  retval = new HashMap<>();
        byte[]                          data = getData(ElkronCommand.INPUT_STATUS);

        for (InputStatus status : InputStatus.values()) {
            List<Integer>   inputs = new ArrayList<>();

            for (int i = 0; i < data.length; i++) {
                if (status == ElkrommFacade.InputStatus.IS_ALL ||
                        (status == ElkrommFacade.InputStatus.IS_CLOSED && data[i] == 0x00) ||
                        (data[i] & status.getBitMask()) != 0) {
                    inputs.add(i + 1);
                }
            }

            if (inputs.size() > 0) {
                retval.put(status, inputs);
            }
        }

        return retval;
    }

    @Override
    public void excludeIncludeInput(byte inputOrdinal, boolean exclude) throws ElkrommException
    {
        ExcludeIncludeInput eii = new ExcludeIncludeInput(inputOrdinal, exclude);
        byte[]              data = ElkrommFactory.getFactory().getExcludeIncludeInputSerializer().serialize(eii);

        sendCommand(ElkronCommand.EXCLUDE_INCLUDE_INPUT, data);
    }

    @Override
    public PeripheralUnits getPeripheralUnitsAddresses() throws ElkrommException
    {
        byte[]  data = getData(ElkronCommand.PERIPHERAL_UNITS_ADDRESSES);

        return ElkrommFactory.getFactory().getPeripheralUnitsSerializer().deserialize(data);
    }

    @Override
    public Checksums getChecksums() throws ElkrommException
    {
        byte[]  data = getData(ElkronCommand.CHECKSUM);
        
        return ElkrommFactory.getFactory().getChecksumsSerializer().deserialize(data);
    }

    @Override
    public Credential[] getUsers() throws ElkrommException
    {
        byte[]  data = getData(ElkronCommand.USERS);

        return ElkrommFactory.getFactory().getUsersSerializer().deserialize(data);
    }

    @Override
    public Credential[] getKeys() throws ElkrommException
    {
        byte[]  data = getData(ElkronCommand.KEYS);

        return ElkrommFactory.getFactory().getKeysSerializer().deserialize(data);
    }

    @Override
    public Expansion[] getExpansions() throws ElkrommException
    {
        byte[]  data = getData(ElkronCommand.EXPANSIONS);

        return ElkrommFactory.getFactory().getExpansionsSerializer().deserialize(data);
    }

    @Override
    public boolean[] getUserEnablings() throws ElkrommException
    {
        boolean[]   retval = new boolean[MAX_CREDENTIALS];
        byte[]      data = getData(ElkronCommand.USER_ENABLINGS);
        int         enablings = ElkrommUtils.getLong(data, 0);

        for (int i = MAX_CREDENTIALS - 1; i >= 0; i--) {
            retval[MAX_CREDENTIALS - 1 - i] = (enablings & (1 << i)) != 0x00;
        }

        return retval;
    }

    @Override
    public void enableDisableUser(byte userOrdinal, boolean enable) throws ElkrommException
    {
        EnableDisableUser   edu = new EnableDisableUser(userOrdinal, enable);
        byte[]              data = ElkrommFactory.getFactory().getEnableDisableUserSerializer().serialize(edu);

        sendCommand(ElkronCommand.ENABLE_DISABLE_USER, data);
    }

    /**
     * Sends a read-style command with no payload, then collects the
     * response: one or more packets are received and cached (via
     * {@link ElkrommPacket#cachePayload}) until the full multi-packet
     * payload for {@code cmd} is complete, {@link #ping()}-ing between
     * packets so as not to overwhelm the panel's hardware.
     *
     * @param cmd the read command to send
     * @return the fully reassembled response payload
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if a communication or threading error occurs, or if the panel does not reply with SYN
     */
    byte[] getData(ElkronCommand cmd) throws ElkrommException
    {
        if (status != Status.ST_LOGGED_IN) throw new IllegalStateException("Wrong status, expected ST_LOGGED_IN but found " + status);

        byte[] data = null;

        try {
            Thread.sleep(delay);
            ElkrommPacket.packetFactoryAllocate(cmd, bcdPlantCode.get(0), bcdPlantCode.get(1), 0, 0, 0, null).serialize(os);
            Thread.sleep(delay);
            if (is.read() != BYTE_SYN) throw new ElkrommException("No SYN received");

            while (data == null) {
                data = ElkrommPacket.deserialize(is).cachePayload(cmdPayloads);
                ping();
            }
        } catch (SocketTimeoutException e) {
            logger.error("Timeout error", e);
            status = Status.ST_TIMED_OUT;
            throw new ElkrommException("Timeout error", e);
        } catch (IOException e) {
            logger.error("Communication error", e);
            throw new ElkrommException("Communication error", e);
        } catch (InterruptedException e) {
            logger.error("Interruption error", e);
            throw new ElkrommException("Interruption error", e);
        }

        return data;
    }

    public void logout() throws ElkrommException
    {
        if (status == Status.ST_NOT_INITIALIZED) throw new IllegalStateException("Wrong status, expected not ST_NOT_INITIALIZED");
        if (status != Status.ST_LOGGED_IN) return;

        try {
            Thread.sleep(delay);
            new Logout(bcdPlantCode.get(0), bcdPlantCode.get(1)).serialize(os);
            Thread.sleep(delay);
            if (is.read() != BYTE_SYN) throw new ElkrommException("No SYN received");

            status = Status.ST_CONNECTED;
        } catch (SocketTimeoutException e) {
            logger.error("Timeout error", e);
            status = Status.ST_TIMED_OUT;
            throw new ElkrommException("Timeout error", e);
        } catch (IOException e) {
            logger.error("Communication error", e);
            throw new ElkrommException("Communication error", e);
        } catch (InterruptedException e) {
            logger.error("Interruption error", e);
            throw new ElkrommException("Interruption error", e);
        }
    }

    @Override
    public Keypad[] getKeypads() throws ElkrommException
    {
        byte[]      data = getData(ElkronCommand.KEYPADS);

        return ElkrommFactory.getFactory().getKeypadsSerializer().deserialize(data);
    }

    @Override
    public ParametersEnablings getParametersEnablings() throws ElkrommException
    {
        byte[]      data = getData(ElkronCommand.PARAMETERS_ENABLINGS);

        return ElkrommFactory.getFactory().getParametersEnablingsSerializer().deserialize(data);
    }

    @Override
    public PhoneNumbersSendingCodes getPhoneNumbersSendingCodes() throws ElkrommException
    {
        byte[]      data = getData(ElkronCommand.PHONE_NUMBERS);

        return ElkrommFactory.getFactory().getPhoneNumbersSendingCodesSerializer().deserialize(data);
    }

    @Override
    public PhoneParameters getPhoneParameters() throws ElkrommException
    {
        byte[]      data = getData(ElkronCommand.PHONE_PARAMETERS);

        return ElkrommFactory.getFactory().getPhoneParametersSerializer().deserialize(data);
    }

    @Override
    public PSTNGSM getPSTNGSM() throws ElkrommException
    {
        byte[]      data = getData(ElkronCommand.PSTN_GSM);

        return ElkrommFactory.getFactory().getPSTNGSMSerializer().deserialize(data);
    }

    @Override
    public Reader[] getReaders() throws ElkrommException
    {
        byte[]      data = getData(ElkronCommand.READERS);

        return ElkrommFactory.getFactory().getReadersSerializer().deserialize(data);
    }

    @Override
    public SMSs getSMSs() throws ElkrommException
    {
        byte[]      data = getData(ElkronCommand.SMS);

        return ElkrommFactory.getFactory().getSMSsSerializer().deserialize(data);
    }

    @Override
    public TimeProgrammer getTimeProgrammer() throws ElkrommException
    {
        byte[]      data = getData(ElkronCommand.TIME_PROGRAMMER);

        return ElkrommFactory.getFactory().getTimeProgrammerSerializer().deserialize(data);
    }

    @Override
    public C200bParameters getC200bParameters() throws ElkrommException
    {
        byte[]      data = getData(ElkronCommand.C200B);

        return ElkrommFactory.getFactory().getC200bParametersSerializer().deserialize(data);
    }

    @Override
    public void setParametersEnablings(ParametersEnablings parametersEnablings) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_PARAMETERS_ENABLINGS, ElkrommFactory.getFactory().getParametersEnablingsSerializer().serialize(parametersEnablings));
    }

    @Override
    public void setAreasAndPartitions(AreasAndPartitions areasAndPartitions) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_PARTITIONS_AND_AREAS, ElkrommFactory.getFactory().getAreasAndPartitionsSerializer().serialize(areasAndPartitions));
    }

    @Override
    public void setPhoneParameters(PhoneParameters phoneParameters) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_PHONE_PARAMETERS, ElkrommFactory.getFactory().getPhoneParametersSerializer().serialize(phoneParameters));
    }

    @Override
    public void setPhoneNumbersSendingCodes(PhoneNumbersSendingCodes phoneNumbersSendingCodes) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_PHONE_NUMBERS, ElkrommFactory.getFactory().getPhoneNumbersSendingCodesSerializer().serialize(phoneNumbersSendingCodes));
    }

    @Override
    public void setC200bParameters(C200bParameters c200bParameters) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_C200B, ElkrommFactory.getFactory().getC200bParametersSerializer().serialize(c200bParameters));
    }

    @Override
    public void setSMSs(SMSs sMSs) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_SMS, ElkrommFactory.getFactory().getSMSsSerializer().serialize(sMSs));
    }

    @Override
    public void setPSTNGSM(PSTNGSM pSTNGSM) throws ElkrommException {
        sendCommand(ElkronCommand.SET_PSTN_GSM, ElkrommFactory.getFactory().getPSTNGSMSerializer().serialize(pSTNGSM));
    }

    @Override
    public void setUsers(Credential[] users) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_USERS, ElkrommFactory.getFactory().getUsersSerializer().serialize(users));
    }

    @Override
    public void setKeys(Credential[] keys) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_KEYS, ElkrommFactory.getFactory().getKeysSerializer().serialize(keys));
    }

    @Override
    public void setSMS(SingleSMS sMS) throws ElkrommException
    {
        sendCommand(ElkronCommand.SMS_PROGRAMMING, ElkrommFactory.getFactory().getSingleSMSSerializer().serialize(sMS));
    }

    @Override
    public void setKeypad(SingleKeypad keypad) throws ElkrommException
    {
        sendCommand(ElkronCommand.KEYPAD_PROGRAMMING, ElkrommFactory.getFactory().getSingleKeypadSerializer().serialize(keypad));
    }

    @Override
    public void setReader(Reader reader) throws ElkrommException
    {
        // FIXME: da provare!?!?
        sendCommand(ElkronCommand.READER_PROGRAMMING, ElkrommFactory.getFactory().getReaderSerializer().serialize(reader));
    }

    @Override
    public void setDayClassCommands(DayClassCommands dayClassCommands) throws ElkrommException
    {
        sendCommand(ElkronCommand.DAY_CLASS_CMDS, ElkrommFactory.getFactory().getDayClassCommandsSerializer().serialize(dayClassCommands));
    }

    @Override
    public void setUser(SingleCredential user) throws ElkrommException
    {
        sendCommand(ElkronCommand.USER_PROGRAMMING, ElkrommFactory.getFactory().getSingleUserSerializer().serialize(user));
    }

    @Override
    public void setKey(SingleCredential key) throws ElkrommException
    {
        sendCommand(ElkronCommand.KEY_PROGRAMMING, ElkrommFactory.getFactory().getSingleKeySerializer().serialize(key));
    }

    @Override
    public void setReaders(Reader[] readers) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_READERS, ElkrommFactory.getFactory().getReadersSerializer().serialize(readers));
    }

    @Override
    public void setTimeProgrammer(TimeProgrammer timeProgrammer) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_TIME_PROGRAMMER, ElkrommFactory.getFactory().getTimeProgrammerSerializer().serialize(timeProgrammer));
    }

    @Override
    public void setExpansions(Expansion[] expansions) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_EXPANSIONS, ElkrommFactory.getFactory().getExpansionsSerializer().serialize(expansions));
    }

    @Override
    public void setKeypads(Keypad[] keypads) throws ElkrommException
    {
        sendCommand(ElkronCommand.SET_KEYPADS, ElkrommFactory.getFactory().getKeypadsSerializer().serialize(keypads));
    }

    @Override
    public void setReadTimeout(int millis) throws ElkrommException
    {
        try {
            endpoint.setReadTimeout(millis);
        } catch (SocketException e) {
            throw new ElkrommException("Error setting read timeout", e);
        }
    }

    @Override
    public int getReadTimeout() throws ElkrommException
    {
        try {
            return endpoint.getReadTimeout();
        } catch (SocketException e) {
            throw new ElkrommException("Error getting read timeout", e);
        }
    }

    @Override
    public void setKeepAlive(boolean on) throws ElkrommException
    {
        try {
            endpoint.setKeepAlive(on);
        } catch (SocketException e) {
            throw new ElkrommException("Error setting keep alive", e);
        }
    }

    @Override
    public boolean getKeepAlive() throws ElkrommException
    {
        try {
            return endpoint.getKeepAlive();
        } catch (SocketException e) {
            throw new ElkrommException("Error getting keep alive", e);
        }
    }
}

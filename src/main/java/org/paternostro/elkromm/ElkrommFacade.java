package org.paternostro.elkromm;

import java.io.IOException;
import java.net.InetAddress;
import java.util.List;
import java.util.Map;

import org.paternostro.elkromm.dto.AreasAndPartitions;
import org.paternostro.elkromm.dto.C200bParameters;
import org.paternostro.elkromm.dto.Checksums;
import org.paternostro.elkromm.dto.Credential;
import org.paternostro.elkromm.dto.DayClassCommands;
import org.paternostro.elkromm.dto.Expansion;
import org.paternostro.elkromm.dto.Keypad;
import org.paternostro.elkromm.dto.PSTNGSM;
import org.paternostro.elkromm.dto.ParametersEnablings;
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
import org.paternostro.mock.ipc.Endpoint;

/**
 * Main entry point of the elkromm library.
 * <p>
 * Provides access to the Elkron MP-508 alarm panel protocol as implemented by
 * the Hi-Connect configuration software: connection lifecycle, reading the
 * panel's configuration and live status, and writing configuration changes.
 * An instance is obtained through {@link ElkrommFactory}, never implemented
 * directly by client code.
 * <p>
 * Typical lifecycle: {@link #init(InetAddress, int, int, int)} (or the
 * {@link #init(Endpoint, int)} variant used for testing against
 * {@code elkromm}'s own emulator), {@link #connect()},
 * {@link #login(int, int)}, then any number of read/write operations,
 * finished by {@link #logout()} and {@link #disconnect()}, or simply by
 * {@link #close()} (so the facade can be used in a try-with-resources
 * statement).
 * <p>
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public interface ElkrommFacade extends AutoCloseable
{
    /** Connection lifecycle state, as tracked by {@link #getStatus()}. */
    enum Status {
        /** No {@code init} call has been made yet. */
        ST_NOT_INITIALIZED,
        /** Initialized but not (or no longer) connected to a panel. */
        ST_DISCONNECTED,
        /** Connected, but {@link #login(int, int)} has not completed yet. */
        ST_CONNECTED,
        /** Connected and logged in; read/write operations are allowed. */
        ST_LOGGED_IN,
        /**
         * Timeout occurred, connection invalidated, discard this one and
         * open a new one.
         * <p>
         * In this state, {@link #close()} will not try to logout, but simply
         * closes the {@link Endpoint}.
         *
         * @since 0.6
         */
        ST_TIMED_OUT
    }

    /** Number of areas supported by the panel. */
    public static final int MAX_AREAS = 4;
    /** Number of partitions (sectors) supported by the panel. */
    public static final int MAX_PARTITIONS = 8;
    /** Number of user/key credentials supported by the panel. */
    public static final int MAX_CREDENTIALS = 32;

    /** Number of proximity key readers supported by the panel. */
    public static final int MAX_READERS = 16;
    /** Number of expansion units supported by the panel. Warning: first expansion (#0) is embedded in the panel, this is the number of expansions that can be added */
    public static final int MAX_EXPANSIONS = 7;
    /** Number of keypads supported by the panel. */
    public static final int MAX_KEYPADS = 8;

    /** Number of logical inputs (sensors) supported by the panel. */
    public static final int MAX_LOGICAL_INPUTS = 64;
    /** Number of physical inputs on a single expansion unit. */
    public static final int MAX_EXP_INPUTS = 8;
    /** Number of physical outputs on main panel. */
    public static final int MAX_PANEL_OUTPUTS = 6;
    /** Number of physical outputs on a single expansion unit. */
    public static final int MAX_EXP_OUTPUTS = 3;
    /** Number of logical output (actuators) supported by the panel. */
    public static final int MAX_LOGICAL_OUTPUTS = MAX_PANEL_OUTPUTS + MAX_EXPANSIONS * MAX_EXP_OUTPUTS;

    /** Number of phone numbers storable by the panel. */
    public static final int MAX_PHONE_NUMBERS = 12;
    /** Maximum length, in digits, of a single phone number. */
    public static final int PHONE_NUMBER_LENGTH = 28; // digits!

    /** Number of configurable SMS message slots. */
    public static final int MAX_SMS = 9;

    /** Maximum payload length of a single on-the-wire packet. */
    public static final int MAX_DATA_LENGTH = 140;
    /** Maximum length of a user/key/etc. display name. */
    public static final int NAME_LENGTH = 24;
    /** Length of the firmware version string of expansions and keypads. */
    public static final int VERSION_LENGTH = 4;
    /** Default user/key/etc. display name. */
    public static final String DEFAULT_NAME = "...                     ";
    /** Maximum length of a single SMS message. */
    public static final int SMS_LENGTH = 40;
    /** Number of scheduled commands per day class ({@link org.paternostro.elkromm.dto.DayClassCommands}). */
    public static final int NUM_COMMANDS = 8;

    /** Framing control byte: Start Of Header. */
    public static final byte BYTE_SOH = 0x01;
    /** Framing control byte: End of TeXt. */
    public static final byte BYTE_ETX = 0x03;
    /** Framing control byte: ACKnowledge. */
    public static final byte BYTE_ACK = 0x06;
    /** Framing control byte: Device Control 1, used to escape other control bytes appearing in payload data. */
    public static final byte BYTE_DC1 = 0x11;
    /** Framing control byte: Negative AcKnowledge. */
    public static final byte BYTE_NAK = 0x15;
    /** Framing control byte: SYNchronous idle, used by the panel as a generic "OK" reply. */
    public static final byte BYTE_SYN = 0x16;

    /** Default value of {@link org.paternostro.elkromm.impl.ElkrommFacadeImpl#delay}, in milliseconds, used until {@link #setDelay(int)} overrides it. Chosen so as not to overwhelm the panel's not-particularly-performant hardware. */
    public static final int DEFAULT_DELAY = 100;

    /**
     * Bitmask identifying one or more partitions (sectors).
     * <p>
     * {@code P_NONE} and {@code P_ALL} are convenience aliases, not real
     * single-bit values: {@code P_NONE} means no bit set, {@code P_ALL}
     * means every bit set.
     */
    // bitmask!
    enum Partition {
        P_NONE(0x00), // not a real bitmask
        P_ONE(0x01),
        P_TWO(0x02),
        P_THREE(0x04),
        P_FOUR(0x08),
        P_FIVE(0x10),
        P_SIX(0x20),
        P_SEVEN(0x40),
        P_EIGHT(0x80),
        P_ALL(0xFF); // not a real bitmask

        private byte value;

        Partition(int value)
        {
            this.value = (byte)value;
        }

        /**
         * Returns the raw bitmask value of this partition.
         *
         * @return the single-bit (or, for {@code P_NONE}/{@code P_ALL}, sentinel) mask
         */
        public byte getValue()
        {
            return value;
        }

        /**
         * Looks up the {@code Partition} matching an exact raw bitmask value.
         *
         * @param value the raw byte value to look up
         * @return the matching {@code Partition}, or {@code null} if none matches
         */
        public static Partition valueOf(byte value)
        {
            for (Partition pivot : Partition.values()) {
                if (pivot.getValue() == value) {
                    return pivot;
                }
            }

            return null;
        }

        /**
         * Checks whether a given partition's bit is set in a bitmask.
         *
         * @param value the bitmask to test
         * @param partition the single partition bit to look for
         * @return {@code true} if {@code partition}'s bit is set in {@code value}
         */
        public static boolean is(byte value, Partition partition) {
            return (value & partition.getValue()) != 0;
        }

        /**
         * Checks whether a bitmask contains only valid partition bits.
         *
         * @param bitmask the bitmask to validate
         * @return {@code true} if no bit outside {@link #P_ALL} is set
         */
        public static boolean isValid(byte bitmask) {
            return (bitmask & ((P_ALL.getValue() ^ 0xFF) & 0xFF)) == 0;
        }
    }

    /**
     * Bitmask of status flags for a single input (sensor), as returned by
     * {@link #getInputStatus()}.
     * <p>
     * {@code IS_CLOSED} is <strong>not</strong> a real bit: an input is
     * considered closed when {@code IS_OPEN} is absent, not by testing a
     * dedicated bit. {@code IS_ALL} is a convenience alias matching every
     * real bit.
     */
    // bitmask!
    enum InputStatus {
        IS_CLOSED(0x00), // WARNING: not a real bit mask! To select a closed input, search for a not open one ;)
        IS_TAMPER(0x01),
        IS_OPEN(0x02),
        IS_ALARM_MEMORY(0x04),
        IS_TAMPER_MEMORY(0x08),
        IS_EXCLUDED(0x10),
        IS_TEMPORARY_EXCLUDED(0x20),
        IS_ALL(0x3f);   // hack to be always true ;)

        private byte bitMask;

        InputStatus(int bitMask)
        {
            this.bitMask = (byte)bitMask;
        }

        /**
         * Returns the raw bitmask value of this status flag.
         *
         * @return the single-bit (or sentinel) mask
         */
        public byte getBitMask()
        {
            return bitMask;
        }

        /**
         * Looks up the {@code InputStatus} matching an exact raw bitmask value.
         *
         * @param value the raw byte value to look up
         * @return the matching {@code InputStatus}, or {@code null} if none matches
         */
        public static InputStatus valueOf(byte value)
        {
            for (InputStatus pivot : InputStatus.values()) {
                if (pivot.getBitMask() == value) {
                    return pivot;
                }
            }

            return null;
        }

        /**
         * Checks whether a given status flag's bit is set in a bitmask.
         *
         * @param value the bitmask to test
         * @param status the single status bit to look for
         * @return {@code true} if {@code status}'s bit is set in {@code value}
         */
        public static boolean is(byte value, InputStatus status) {
            return (value & status.getBitMask()) != 0;
        }

        /**
         * Checks whether a bitmask contains only valid status bits.
         *
         * @param bitmask the bitmask to validate
         * @return {@code true} if no bit outside {@link #IS_ALL} is set
         */
        public static boolean isValid(byte bitmask) {
            return (bitmask & ((IS_ALL.getBitMask() ^ 0xFF) & 0xFF)) == 0;
        }
    }

    /**
     * Sets the delay used to communicate to the panel, whose hardware is not so much performant.
     * Hint: set to 0 (zero) to obtain maximum speed (i.e.: during unit test that do not use a hardware panel)
     * 
     * @param delay delay in ms, defaults to {@link #DEFAULT_DELAY}
     * @throws ElkrommException if the parameter is less than zero
     * @since 0.5
     */
    void setDelay(int delay) throws ElkrommException;
    
    /**
     * Initializes this facade to connect to a real panel over TCP/IP.
     *
     * @param inetAddr address of the panel's LAN expansion board
     * @param port TCP port the panel is listening on (protocol default: 8030)
     * @param plantCode installer/plant identification code, used later at {@link #login(int, int)} time
     * @param connectionTimeout the connection timeout, in milliseconds ({@value Endpoint#INFINITE_TIMEOUT} means no timeout)
     * @throws IOException if the underlying endpoint cannot be prepared
     * @throws IllegalStateException if already initialized
     * @since 0.1
     */
    void init(InetAddress inetAddr, int port, int plantCode, int connectionTimeout) throws IOException;

    /**
     * Initializes this facade around an already-built {@link Endpoint}.
     * <p>
     * Used to connect to the bundled emulator (see {@code org.paternostro.elkromm.emulator})
     * instead of a real panel, typically via an in-memory pipe endpoint from {@code mock-ipc}.
     * <p>
     * The facade takes over the lifecycle of the endpoint: it is connected by
     * {@link #connect()} (a no-op for endpoints that are connected by
     * construction) and closed by {@link #disconnect()} or {@link #close()}.
     *
     * @param endpoint the endpoint to communicate through
     * @param plantCode installer/plant identification code, used later at {@link #login(int, int)} time
     * @throws IllegalStateException if already initialized
     * @since 0.4
     */
    void init(Endpoint endpoint, int plantCode);

    /**
     * Returns the current connection lifecycle state.
     *
     * @return the current {@link Status}
     * @since 0.1
     */
    Status getStatus();

    /**
     * Opens the connection to the panel (or emulator) configured by {@code init}.
     *
     * @throws IllegalStateException if not currently initialized
     * @throws ElkrommException if the connection cannot be established
     * @since 0.1
     */
    void connect() throws ElkrommException;

    /**
     * Closes the connection to the panel (or emulator).
     * <p>
     * This is the counterpart of {@link #connect()} and works at transport
     * level only: it does not log out, so {@link #logout()} must be called
     * first if a session is open. Calling it on an already disconnected
     * facade has no effect. See {@link #close()} for a method that tears
     * everything down in one call.
     *
     * @throws ElkrommException if an error occurs while disconnecting
     * @throws IllegalStateException if the facade is not initialized or is still
     *         logged in ({@link Status#ST_LOGGED_IN})
     * @since 0.1
     */
    void disconnect() throws ElkrommException;

    /**
     * Releases the connection, whatever its current state: logs out if a
     * session is open and then closes the endpoint, even if the logout fails.
     * <p>
     * Does nothing if the facade is not initialized. The endpoint is closed
     * even when the facade is already disconnected (this releases endpoints
     * that are connected by construction and were never passed through
     * {@link #connect()}), which is harmless because closing an
     * {@link Endpoint} is idempotent; so this method can safely be called more
     * than once. If both the logout and the closing of the endpoint fail, the
     * logout failure is the one propagated and the other one is only logged.
     *
     * @throws ElkrommException if the logout or the closing of the endpoint
     *         fails
     * @since 0.6
     */
    @Override
    void close() throws ElkrommException;

    /**
     * Performs the HELLO/LOGIN/SEND handshake required before any other
     * operation is allowed.
     *
     * @param plantCode installer/plant identification code
     * @param technicalCode installer's technical access code
     * @throws IllegalStateException if not currently connected
     * @throws ElkrommException if the handshake fails (e.g. wrong codes, protocol error)
     * @since 0.1
     */
    void login(int plantCode, int technicalCode) throws ElkrommException;

    /**
     * Sends a keepalive (SEND) to the panel.
     *
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the keepalive fails
     * @since 0.1
     */
    void ping() throws ElkrommException;

    /**
     * Reads areas and partitions configuration ("blocco A").
     *
     * @return the areas/partitions configuration
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.1
     */
    AreasAndPartitions getAreasAndPartitions() throws ElkrommException;

    /**
     * Reads which partitions are currently armed.
     *
     * @return the current system (partition arming) status
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.1
     */
    SystemStatus getSystemStatus() throws ElkrommException;

    /**
     * Arms or disarms a single partition.
     *
     * @param partition the partition to act on
     * @param arm {@code true} to arm, {@code false} to disarm
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the command fails
     * @since 0.1 (as {@code armDisarmSector} before 0.5)
     */
    void armDisarmPartition(Partition partition, boolean arm) throws ElkrommException;

    /**
     * Reads the raw per-input status byte array, one byte per input, exactly
     * as returned by the panel.
     *
     * @return the raw input status bytes
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.5
     */
    byte[] getRawInputStatus() throws ElkrommException;

    /**
     * Reads the status of all inputs, grouped by {@link InputStatus} flag.
     *
     * @return a map from each status flag to the (1-based) ordinals of the inputs currently in that state
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.1
     */
    Map<InputStatus,List<Integer>> getInputStatus() throws ElkrommException;

    /**
     * Excludes or re-includes a single input from the alarm logic.
     *
     * @param inputOrdinal 1-based ordinal of the input to act on
     * @param exclude {@code true} to exclude, {@code false} to include
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the command fails
     * @since 0.1
     */
    void excludeIncludeInput(byte inputOrdinal, boolean exclude) throws ElkrommException;

    /**
     * Reads the addresses of all peripheral units (keypads, readers, expansions).
     *
     * @return the peripheral unit addresses
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.1
     */
    PeripheralUnits getPeripheralUnitsAddresses() throws ElkrommException;

    /**
     * Reads the per-block checksums maintained by the panel, useful to detect
     * configuration changes without re-reading every block.
     *
     * @return the current checksums
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.1
     */
    Checksums getChecksums() throws ElkrommException;

    /**
     * Reads all user credentials.
     *
     * @return the configured users
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.1
     */
    Credential[] getUsers() throws ElkrommException;

    /**
     * Reads all proximity key credentials.
     *
     * @return the configured keys
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.1
     */
    Credential[] getKeys() throws ElkrommException;

    /**
     * Reads all expansion units ("blocco B").
     *
     * @return the configured expansions
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.1
     */
    Expansion[] getExpansions() throws ElkrommException;

    /**
     * Reads which users are currently enabled.
     *
     * @return a flag array, one entry per user, {@code true} if enabled
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.1
     */
    boolean[] getUserEnablings() throws ElkrommException;

    /**
     * Enables or disables a single user.
     *
     * @param userOrdinal 1-based ordinal of the user to act on (user 0 is TECNICO/installer)
     * @param enable {@code true} to enable, {@code false} to disable
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the command fails
     * @since 0.1
     */
    void enableDisableUser(byte userOrdinal, boolean enable) throws ElkrommException;

    /**
     * Logs out of the current session, without closing the underlying connection.
     *
     * @throws IllegalStateException if not currently initialized
     * @throws ElkrommException if the logout fails
     * @since 0.1
     */
    void logout() throws ElkrommException;

    // v0.3 APIs
    /**
     * Reads all configured keypads.
     *
     * @return the configured keypads
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.3 (as {@code getKeyboards} before 0.6)
     */
    Keypad[] getKeypads() throws ElkrommException;

    /**
     * Reads general system parameters and enablings.
     *
     * @return the current parameters/enablings
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.3
     */
    ParametersEnablings getParametersEnablings() throws ElkrommException;

    /**
     * Reads the per-phone-number event sending codes.
     *
     * @return the current sending codes
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.3
     */
    PhoneNumbersSendingCodes getPhoneNumbersSendingCodes() throws ElkrommException;

    /**
     * Reads the telephone dialer parameters.
     *
     * @return the current phone parameters
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.3
     */
    PhoneParameters getPhoneParameters() throws ElkrommException;

    /**
     * Reads the PSTN/GSM line configuration.
     *
     * @return the current PSTN/GSM configuration
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.3
     */
    PSTNGSM getPSTNGSM() throws ElkrommException;

    /**
     * Reads all configured proximity key readers.
     *
     * @return the configured readers
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.3
     */
    Reader[] getReaders() throws ElkrommException;

    /**
     * Reads the configured SMS message texts.
     *
     * @return the configured SMS messages
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.3
     */
    SMSs getSMSs() throws ElkrommException;

    /**
     * Reads the C200B (remote alarm receiver) configuration.
     *
     * @return the current C200B configuration
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.3
     */
    C200bParameters getC200bParameters() throws ElkrommException;

    /**
     * Reads the weekly time programmer configuration.
     *
     * @return the current time programmer configuration
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the read fails
     * @since 0.3
     */
    TimeProgrammer getTimeProgrammer() throws ElkrommException;

    /**
     * Arms or disarms multiple partitions in a single command.
     *
     * @param partitions bitmask (see {@link Partition}) selecting which partitions to act on
     * @param armingMask bitmask of the same shape, with a bit set for each partition to arm
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the command fails
     * @since 0.3 (as {@code armDisarmSectors} before 0.5)
     */
    void armDisarmPartitions(byte partitions, byte armingMask) throws ElkrommException;

    // setters
    /**
     * Writes general system parameters and enablings.
     *
     * @param parametersEnablings the parameters/enablings to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setParametersEnablings(ParametersEnablings parametersEnablings) throws ElkrommException;

    /**
     * Writes areas and partitions configuration ("blocco A").
     *
     * @param areasAndPartitions the configuration to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setAreasAndPartitions(AreasAndPartitions areasAndPartitions) throws ElkrommException;

    /**
     * Writes the telephone dialer parameters.
     *
     * @param phoneParameters the parameters to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setPhoneParameters(PhoneParameters phoneParameters) throws ElkrommException;

    /**
     * Writes the per-phone-number event sending codes.
     *
     * @param phoneNumbersSendingCodes the sending codes to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setPhoneNumbersSendingCodes(PhoneNumbersSendingCodes phoneNumbersSendingCodes) throws ElkrommException;

    /**
     * Writes the C200B (remote alarm receiver) configuration.
     *
     * @param c200bParameters the configuration to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setC200bParameters(C200bParameters c200bParameters) throws ElkrommException;

    /**
     * Writes all configured SMS message texts in a single block.
     *
     * @param sMSs the SMS messages to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setSMSs(SMSs sMSs) throws ElkrommException;

    /**
     * Writes the PSTN/GSM line configuration.
     *
     * @param pSTNGSM the configuration to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setPSTNGSM(PSTNGSM pSTNGSM) throws ElkrommException;

    /**
     * Writes all user credentials in a single block.
     *
     * @param users the users to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setUsers(Credential[] users) throws ElkrommException;

    /**
     * Writes all proximity key credentials in a single block.
     *
     * @param keys the keys to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setKeys(Credential[] keys) throws ElkrommException;

    /**
     * Writes a single SMS message, identified by its index.
     *
     * @param sMS the message (with its index) to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setSMS(SingleSMS sMS) throws ElkrommException;

    /**
     * Writes the configuration of a single keypad, identified by its index.
     *
     * @param keypad the keypad configuration (with its index) to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3 (as {@code setKeyboard} before 0.6)
     */
    void setKeypad(SingleKeypad keypad) throws ElkrommException;

    /**
     * Writes the configuration of a single proximity key reader.
     * <p>
     * Unlike other single-instance writes, the reader is identified by the
     * {@code address} field of {@link Reader} itself rather than by a
     * separate index wrapper.
     *
     * @param reader the reader configuration to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setReader(Reader reader) throws ElkrommException;

    /**
     * Writes the scheduled commands for a single day class (working day,
     * pre-holiday or holiday).
     *
     * @param dayClassCommands the day class and its scheduled commands
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.3
     */
    void setDayClassCommands(DayClassCommands dayClassCommands) throws ElkrommException;

    // v0.5 APIs
    /**
     * Writes the configuration of a single user, identified by its index.
     *
     * @param user the user configuration (with its index) to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.5
     */
    void setUser(SingleCredential user) throws ElkrommException;

    /**
     * Writes the configuration of a single key, identified by its index.
     *
     * @param key the key configuration (with its index) to write
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.5
     */
    void setKey(SingleCredential key) throws ElkrommException;

    // v0.6 APIs
    /**
     * Writes the configuration of all the proximity key readers in a single block
     * ({@link ElkronCommand#SET_READERS}).
     * <p>
     * Unlike {@link #setReader(Reader)}, which writes one reader, this replaces the
     * whole set; the block checksum is computed by the library.
     *
     * @param readers the configuration of all the readers
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.6
     */
    void setReaders(Reader[] readers) throws ElkrommException;

    /**
     * Writes the whole time programmer configuration in a single block
     * ({@link ElkronCommand#SET_TIME_PROGRAMMER}): the day class of each weekday and the
     * scheduled commands of every day class.
     *
     * @param timeProgrammer the time programmer configuration
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.6
     */
    void setTimeProgrammer(TimeProgrammer timeProgrammer) throws ElkrommException;

    /**
     * Writes the configuration of all the expansions in a single block
     * ({@link ElkronCommand#SET_EXPANSIONS}), including the unit embedded in the panel.
     *
     * @param expansions the configuration of all the expansions
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.6
     */
    void setExpansions(Expansion[] expansions) throws ElkrommException;

    /**
     * Writes the configuration of all the keypads in a single block
     * ({@link ElkronCommand#SET_KEYPADS}).
     * <p>
     * Unlike {@link #setKeypad(SingleKeypad)}, which writes one keypad, this replaces the
     * whole set.
     *
     * @param keypads the configuration of all the keypads
     * @throws IllegalStateException if not currently logged in
     * @throws ElkrommException if the write fails
     * @since 0.6
     */
    void setKeypads(Keypad[] keypads) throws ElkrommException;

    /**
     * Enable/disable read timeout with the specified timeout, in milliseconds.
     * See {@link Endpoint#setReadTimeout(int)} .
     *
     * @param millis the specified timeout, in milliseconds.
     * @exception ElkrommException if there is an error
     * in the underlying protocol, such as a TCP error.
     * @since 0.6
     * @see #getReadTimeout()
     * @see Endpoint#setReadTimeout(int)
     */
    void setReadTimeout(int millis) throws ElkrommException;

    /**
     * Returns setting for read timeout.
     * See {@link Endpoint#getReadTimeout()} .
     *
     * @return the setting for read timeout
     * @exception ElkrommException if there is an error
     * in the underlying protocol, such as a TCP error.
     * @since 0.6
     * @see #setReadTimeout(int)
     * @see Endpoint#getReadTimeout()
     */
    int getReadTimeout() throws ElkrommException;

    /**
     * Enable/disable keep alive.
     * See {@link Endpoint#setKeepAlive(boolean)} .
     *
     * @param on  whether or not to have socket keep alive turned on.
     * @exception ElkrommException if there is an error
     * in the underlying protocol, such as a TCP error.
     * @since 0.6
     * @see #getKeepAlive()
     * @see Endpoint#setKeepAlive(boolean)
     */
    void setKeepAlive(boolean on) throws ElkrommException;

    /**
     * Tests if keep alive is enabled.
     * See {@link Endpoint#getKeepAlive()} .
     *
     * @return a {@code boolean} indicating whether or not
     *         keep alive is enabled.
     * @exception ElkrommException if there is an error
     * in the underlying protocol, such as a TCP error.
     * @since 0.6
     * @see #setKeepAlive(boolean)
     * @see Endpoint#getKeepAlive()
     */
    boolean getKeepAlive() throws ElkrommException;
}

package org.paternostro.elkromm;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.util.Properties;

import org.paternostro.elkromm.impl.ElkrommFacadeImpl;
import org.paternostro.elkromm.impl.PacketQueueImpl;
import org.paternostro.elkromm.serializer.AreasAndPartitions;
import org.paternostro.elkromm.serializer.C200bParameters;
import org.paternostro.elkromm.serializer.Checksums;
import org.paternostro.elkromm.serializer.Commands;
import org.paternostro.elkromm.serializer.DayClassCommands;
import org.paternostro.elkromm.serializer.ElkrommSerializer;
import org.paternostro.elkromm.serializer.EnableDisableUser;
import org.paternostro.elkromm.serializer.ExcludeIncludeInput;
import org.paternostro.elkromm.serializer.Expansions;
import org.paternostro.elkromm.serializer.Input;
import org.paternostro.elkromm.serializer.Key;
import org.paternostro.elkromm.serializer.Keypad;
import org.paternostro.elkromm.serializer.Keypads;
import org.paternostro.elkromm.serializer.Keys;
import org.paternostro.elkromm.serializer.Login;
import org.paternostro.elkromm.serializer.Output;
import org.paternostro.elkromm.serializer.PSTNGSM;
import org.paternostro.elkromm.serializer.ParametersEnablings;
import org.paternostro.elkromm.serializer.PartitionArming;
import org.paternostro.elkromm.serializer.PeripheralUnits;
import org.paternostro.elkromm.serializer.PhoneNumber;
import org.paternostro.elkromm.serializer.PhoneNumbersSendingCodes;
import org.paternostro.elkromm.serializer.PhoneParameters;
import org.paternostro.elkromm.serializer.Reader;
import org.paternostro.elkromm.serializer.Readers;
import org.paternostro.elkromm.serializer.SMS;
import org.paternostro.elkromm.serializer.SMSs;
import org.paternostro.elkromm.serializer.SingleKey;
import org.paternostro.elkromm.serializer.SingleKeypad;
import org.paternostro.elkromm.serializer.SingleSMS;
import org.paternostro.elkromm.serializer.SingleUser;
import org.paternostro.elkromm.serializer.SystemStatus;
import org.paternostro.elkromm.serializer.TimeProgrammer;
import org.paternostro.elkromm.serializer.User;
import org.paternostro.elkromm.serializer.UserEnablings;
import org.paternostro.elkromm.serializer.Users;
import org.paternostro.mock.ipc.Endpoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pluggable factory for {@link ElkrommFacade}, {@link PacketQueue} and every
 * {@link ElkrommSerializer} used by the library.
 * <p>
 * Every component this factory hands out can be overridden by dropping an
 * {@code ElkrommFactory.properties} file on the classpath: each component has
 * a {@code *_CLASS} property key (its default implementation class name is
 * given by the matching {@code *_DEFAULT} constant) that, if present in the
 * properties file, is instantiated instead via reflection. The factory itself
 * can be swapped the same way, through {@link #CLASS_NAME_PROPERTY}. This
 * allows advanced users to plug in alternative serializers or a custom
 * {@link ElkrommFacade} implementation without touching library code.
 * <p>
 * Copyright Ugo Paternostro 2017-2026. Licensed under the EUPL-1.2 or later.
 */
public class ElkrommFactory {
    /** Logger shared by this factory and the components it instantiates by default. */
    public static final Logger logger = LoggerFactory.getLogger(ElkrommFactory.class);

    /** Name of the optional classpath properties file used to override components. */
    public static final String PROPERTIES_FILE_NAME = "ElkrommFactory.properties";
    /** Property key used to override the {@code ElkrommFactory} implementation class itself. */
    public static final String CLASS_NAME_PROPERTY  = "org.paternostro.elkromm.ElkrommFactory.class";
    /** Default {@code ElkrommFactory} implementation class name. */
    public static final String CLASS_NAME_DEFAULT   = "org.paternostro.elkromm.ElkrommFactory";

    private static volatile ElkrommFactory   singleton = null;

    /**
     * Returns the singleton factory instance, creating it on first call.
     * <p>
     * If {@code ElkrommFactory.properties} is present on the classpath and
     * names an alternative implementation class via
     * {@link #CLASS_NAME_PROPERTY}, that class is instantiated instead of
     * this default implementation.
     *
     * @return the singleton factory instance
     */
    public static ElkrommFactory getFactory()
    {
        ElkrommFactory   retval = singleton;

        if (retval == null) {
            synchronized (ElkrommFactory.class) {
                retval = singleton;

                if (retval == null) {
                    Properties  p = new Properties();

                    try (InputStream propertiesStream = ElkrommFactory.class.getResourceAsStream(PROPERTIES_FILE_NAME)) {
                        if (propertiesStream != null) {
                            p.load(propertiesStream);
                        }
                    } catch (IOException e) {
                        logger.warn("Error reading " + PROPERTIES_FILE_NAME + ", using defaults", e);
                    }

                    String className = p.getProperty(CLASS_NAME_PROPERTY, CLASS_NAME_DEFAULT);

                    try {
                        retval = Class.forName(className, false, ElkrommFactory.class.getClassLoader())
                                        .asSubclass(ElkrommFactory.class)
                                        .getDeclaredConstructor()
                                        .newInstance();
                    } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                        logger.warn("Cannot instantiate class " + className + ", using default class", e);
                        retval = new ElkrommFactory();
                    }

                    /*
                     * Configure the new instance before publishing it in 'instance': other threads calling
                     * getInstance() must never see a ElkrommFactory that does not have its properties yet
                     */
                    retval.setProperties(p);
                    singleton = retval;
                }
            }
        }

        return retval;
    }

    /**
     * The constants below come in {@code *_CLASS}/{@code *_DEFAULT} pairs,
     * one pair per pluggable component (the {@link ElkrommFacade}
     * implementation, then one {@link ElkrommSerializer} per DTO type). The
     * {@code *_CLASS} constant is the properties-file key used to override
     * the component; {@code *_DEFAULT} is the class name used when no
     * override is configured. See the class-level documentation for details.
     */
    public static final String FACADE_CLASS                         = "org.paternostro.elkromm.ElkrommFactory.ElkrommFacade.class";
    public static final String FACADE_DEFAULT                       = "org.paternostro.elkromm.impl.ElkrommFacadeImpl";

    public static final String AREAS_AND_PARTITIONS_CLASS           = "org.paternostro.elkromm.ElkrommFactory.AreasAndPartitions.class";
    public static final String AREAS_AND_PARTITIONS_DEFAULT         = "org.paternostro.elkromm.serializer.AreasAndPartitions";

    public static final String USERS_CLASS                          = "org.paternostro.elkromm.ElkrommFactory.Users.class";
    public static final String USERS_DEFAULT                        = "org.paternostro.elkromm.serializer.Users";

    public static final String CHECKSUMS_CLASS                      = "org.paternostro.elkromm.ElkrommFactory.Checksums.class";
    public static final String CHECKSUMS_DEFAULT                    = "org.paternostro.elkromm.serializer.Checksums";

    public static final String KEYS_CLASS                           = "org.paternostro.elkromm.ElkrommFactory.Keys.class";
    public static final String KEYS_DEFAULT                         = "org.paternostro.elkromm.serializer.Keys";

    public static final String EXPANSIONS_CLASS                     = "org.paternostro.elkromm.ElkrommFactory.Expansions.class";
    public static final String EXPANSIONS_DEFAULT                   = "org.paternostro.elkromm.serializer.Expansions";

    public static final String PERIPHERAL_UNITS_CLASS               = "org.paternostro.elkromm.ElkrommFactory.PeripheralUnits.class";
    public static final String PERIPHERAL_UNITS_DEFAULT             = "org.paternostro.elkromm.serializer.PeripheralUnits";

    public static final String SYSTEM_STATUS_CLASS                  = "org.paternostro.elkromm.ElkrommFactory.SystemStatus.class";
    public static final String SYSTEM_STATUS_DEFAULT                = "org.paternostro.elkromm.serializer.SystemStatus";

    public static final String INPUT_CLASS                          = "org.paternostro.elkromm.ElkrommFactory.Input.class";
    public static final String INPUT_DEFAULT                        = "org.paternostro.elkromm.serializer.Input";

    public static final String OUTPUT_CLASS                         = "org.paternostro.elkromm.ElkrommFactory.Output.class";
    public static final String OUTPUT_DEFAULT                       = "org.paternostro.elkromm.serializer.Output";

    public static final String KEYPADS_CLASS                        = "org.paternostro.elkromm.ElkrommFactory.Keypads.class";
    public static final String KEYPADS_DEFAULT                      = "org.paternostro.elkromm.serializer.Keypads";

    public static final String READER_CLASS                         = "org.paternostro.elkromm.ElkrommFactory.Reader.class";
    public static final String READER_DEFAULT                       = "org.paternostro.elkromm.serializer.Reader";

    public static final String READERS_CLASS                        = "org.paternostro.elkromm.ElkrommFactory.Readers.class";
    public static final String READERS_DEFAULT                      = "org.paternostro.elkromm.serializer.Readers";

    public static final String PARAMETERS_ENABLINGS_CLASS           = "org.paternostro.elkromm.ElkrommFactory.ParametersEnablings.class";
    public static final String PARAMETERS_ENABLINGS_DEFAULT         = "org.paternostro.elkromm.serializer.ParametersEnablings";

    public static final String COMMANDS_CLASS                       = "org.paternostro.elkromm.ElkrommFactory.Commands.class";
    public static final String COMMANDS_DEFAULT                     = "org.paternostro.elkromm.serializer.Commands";

    public static final String DAY_CLASS_COMMANDS_CLASS             = "org.paternostro.elkromm.ElkrommFactory.DayClassCommands.class";
    public static final String DAY_CLASS_COMMANDS_DEFAULT           = "org.paternostro.elkromm.serializer.DayClassCommands";

    public static final String TIME_PROGRAMMER_CLASS                = "org.paternostro.elkromm.ElkrommFactory.TimeProgrammer.class";
    public static final String TIME_PROGRAMMER_DEFAULT              = "org.paternostro.elkromm.serializer.TimeProgrammer";

    public static final String PHONE_PARAMETERS_CLASS               = "org.paternostro.elkromm.ElkrommFactory.PhoneParameters.class";
    public static final String PHONE_PARAMETERS_DEFAULT             = "org.paternostro.elkromm.serializer.PhoneParameters";

    public static final String PSTN_GSM_CLASS                       = "org.paternostro.elkromm.ElkrommFactory.PSTNGSM.class";
    public static final String PSTN_GSM_DEFAULT                     = "org.paternostro.elkromm.serializer.PSTNGSM";

    public static final String PHONE_NUMBER_CLASS                   = "org.paternostro.elkromm.ElkrommFactory.PhoneNumber.class";
    public static final String PHONE_NUMBER_DEFAULT                 = "org.paternostro.elkromm.serializer.PhoneNumber";

    public static final String PHONE_NUMBERS_SENDING_CODES_CLASS    = "org.paternostro.elkromm.ElkrommFactory.PhoneNumbersSendingCodes.class";
    public static final String PHONE_NUMBERS_SENDING_CODES_DEFAULT  = "org.paternostro.elkromm.serializer.PhoneNumbersSendingCodes";

    public static final String SMS_CLASS                            = "org.paternostro.elkromm.ElkrommFactory.SMS.class";
    public static final String SMS_DEFAULT                          = "org.paternostro.elkromm.serializer.SMS";

    public static final String SMSs_CLASS                           = "org.paternostro.elkromm.ElkrommFactory.SMSs.class";
    public static final String SMSs_DEFAULT                         = "org.paternostro.elkromm.serializer.SMSs";

    public static final String SINGLE_SMS_CLASS                     = "org.paternostro.elkromm.ElkrommFactory.SingleSMS.class";
    public static final String SINGLE_SMS_DEFAULT                   = "org.paternostro.elkromm.serializer.SingleSMS";

    public static final String C200B_PARAMETERS_CLASS               = "org.paternostro.elkromm.ElkrommFactory.C200bParameters.class";
    public static final String C200B_PARAMETERS_DEFAULT             = "org.paternostro.elkromm.serializer.C200bParameters";

    public static final String PARTITION_ARMING_CLASS               = "org.paternostro.elkromm.ElkrommFactory.PartitionArming.class";
    public static final String PARTITION_ARMING_DEFAULT             = "org.paternostro.elkromm.serializer.PartitionArming";

    public static final String ENABLE_DISABLE_USER_CLASS            = "org.paternostro.elkromm.ElkrommFactory.EnableDisableUser.class";
    public static final String ENABLE_DISABLE_USER_DEFAULT          = "org.paternostro.elkromm.serializer.EnableDisableUser";

    public static final String EXCLUDE_INCLUDE_INPUT_CLASS          = "org.paternostro.elkromm.ElkrommFactory.ExcludeIncludeInput.class";
    public static final String EXCLUDE_INCLUDE_INPUT_DEFAULT        = "org.paternostro.elkromm.serializer.ExcludeIncludeInput";

    public static final String USER_CLASS                           = "org.paternostro.elkromm.ElkrommFactory.User.class";
    public static final String USER_DEFAULT                         = "org.paternostro.elkromm.serializer.User";

    public static final String KEY_CLASS                            = "org.paternostro.elkromm.ElkrommFactory.Key.class";
    public static final String KEY_DEFAULT                          = "org.paternostro.elkromm.serializer.Key";

    public static final String SINGLE_USER_CLASS                    = "org.paternostro.elkromm.ElkrommFactory.SingleUser.class";
    public static final String SINGLE_USER_DEFAULT                  = "org.paternostro.elkromm.serializer.SingleUser";

    public static final String SINGLE_KEY_CLASS                     = "org.paternostro.elkromm.ElkrommFactory.SingleKey.class";
    public static final String SINGLE_KEY_DEFAULT                   = "org.paternostro.elkromm.serializer.SingleKey";

    public static final String KEYPAD_CLASS                         = "org.paternostro.elkromm.ElkrommFactory.Keypad.class";
    public static final String KEYPAD_DEFAULT                       = "org.paternostro.elkromm.serializer.Keypad";

    public static final String SINGLE_KEYPAD_CLASS                  = "org.paternostro.elkromm.ElkrommFactory.SingleKeypad.class";
    public static final String SINGLE_KEYPAD_DEFAULT                = "org.paternostro.elkromm.serializer.SingleKeypad";

    public static final String PACKET_QUEUE_CLASS                   = "org.paternostro.elkromm.ElkrommFactory.PacketQueue.class";
    public static final String PACKET_QUEUE_DEFAULT                 = "org.paternostro.elkromm.impl.PacketQueueImpl";

    public static final String LOGIN_CLASS                          = "org.paternostro.elkromm.ElkrommFactory.Login.class";
    public static final String LOGIN_DEFAULT                        = "org.paternostro.elkromm.serializer.Login";

    public static final String USER_ENABLINGS_CLASS                 = "org.paternostro.elkromm.ElkrommFactory.UserEnablings.class";
    public static final String USER_ENABLINGS_DEFAULT               = "org.paternostro.elkromm.serializer.UserEnablings";

    private Properties  properties;

    /** Creates a factory with no overrides configured. */
    protected ElkrommFactory()
    {
        this.properties = new Properties();
    }

    private void setProperties(Properties properties)
    {
        this.properties = properties;
    }

    private ElkrommFacade allocateElkrommFacade() {
        ElkrommFacade   retval = null;
        String          className = properties.getProperty(FACADE_CLASS, FACADE_DEFAULT);

        try {
            retval = Class.forName(className, false, ElkrommFacade.class.getClassLoader())
                            .asSubclass(ElkrommFacade.class)
                            .getDeclaredConstructor()
                            .newInstance();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            logger.warn("Cannot instantiate class " + className + ", using default class", e);
            retval = new ElkrommFacadeImpl();
        }

        return retval;
    }

    /**
     * Creates and initializes an {@link ElkrommFacade} connected to a real
     * panel over TCP/IP.
     *
     * @param inetAddr address of the panel's LAN expansion board
     * @param port TCP port the panel is listening on
     * @param plantCode installer/plant identification code
     * @return the initialized facade, not yet connected (see {@link ElkrommFacade#connect()})
     * @throws IOException if the facade cannot be initialized
     */
    public ElkrommFacade getElkrommFacade(InetAddress inetAddr, int port, int plantCode) throws IOException
    {
        return getElkrommFacade(inetAddr, port, plantCode, Endpoint.INFINITE_TIMEOUT);
    }

    /**
     * Creates and initializes an {@link ElkrommFacade} connected to a real
     * panel over TCP/IP with a given connection timeout.
     *
     * @param inetAddr address of the panel's LAN expansion board
     * @param port TCP port the panel is listening on
     * @param plantCode installer/plant identification code
     * @param connectionTimeout the connection timeout, in milliseconds ({@value Endpoint#INFINITE_TIMEOUT} means no timeout)
     * @return the initialized facade, not yet connected (see {@link ElkrommFacade#connect()})
     * @throws IOException if the facade cannot be initialized
     * @since 0.6
     */
    public ElkrommFacade getElkrommFacade(InetAddress inetAddr, int port, int plantCode, int connectionTimeout) throws IOException
    {
        ElkrommFacade retval = allocateElkrommFacade();

        retval.init(inetAddr, port, plantCode, connectionTimeout);

        return retval;
    }

    /**
     * Creates and initializes an {@link ElkrommFacade} around an
     * already-built {@link Endpoint}, typically used to talk to the bundled
     * emulator instead of a real panel.
     *
     * @param endpoint the endpoint to communicate through
     * @param plantCode installer/plant identification code
     * @return the initialized facade, not yet connected (see {@link ElkrommFacade#connect()})
     */
    public ElkrommFacade getElkrommFacade(Endpoint endpoint, int plantCode)
    {
        ElkrommFacade retval = allocateElkrommFacade();

        retval.init(endpoint, plantCode);

        return retval;
    }

    private ElkrommSerializer<?> getSerializer(String key, String defaultClass, Class<? extends ElkrommSerializer<?>> serializerClass)
    {
        ElkrommSerializer<?>    retval = null;
        String                  className = properties.getProperty(key, defaultClass);

        try {
            retval = (ElkrommSerializer<?>)Class.forName(className).newInstance();
        } catch (ClassNotFoundException e) {
            logger.warn("Class " + className + " not found, using defaults", e);
        } catch (InstantiationException|IllegalAccessException e) {
            logger.warn("Class " + className + " instantiation error, using defaults", e);
        } catch (ClassCastException e) {
            logger.warn("Cannot cast class " + className + " to ElkrommSerializer<?>, using defaults", e);
        } finally {
            if (retval == null) {
                try {
                    retval = serializerClass.newInstance();
                } catch (InstantiationException|IllegalAccessException e) {
                    logger.error("Class " + serializerClass.getName() + " cannot be instantiated!", e);
                }
            }
        }

        return retval;
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.AreasAndPartitions}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.AreasAndPartitions> getAreasAndPartitionsSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.AreasAndPartitions>)getSerializer(AREAS_AND_PARTITIONS_CLASS, AREAS_AND_PARTITIONS_DEFAULT, AreasAndPartitions.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Credential[]}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Credential[]> getUsersSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Credential[]>)getSerializer(USERS_CLASS, USERS_DEFAULT, Users.class);

    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Checksums}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Checksums> getChecksumsSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Checksums>)getSerializer(CHECKSUMS_CLASS, CHECKSUMS_DEFAULT, Checksums.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Credential[]}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Credential[]> getKeysSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Credential[]>)getSerializer(KEYS_CLASS, KEYS_DEFAULT, Keys.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Expansion[]}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Expansion[]> getExpansionsSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Expansion[]>)getSerializer(EXPANSIONS_CLASS, EXPANSIONS_DEFAULT, Expansions.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.PeripheralUnits}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.PeripheralUnits> getPeripheralUnitsSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.PeripheralUnits>)getSerializer(PERIPHERAL_UNITS_CLASS, PERIPHERAL_UNITS_DEFAULT, PeripheralUnits.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.SystemStatus}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.SystemStatus> getSystemStatusSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.SystemStatus>)getSerializer(SYSTEM_STATUS_CLASS, SYSTEM_STATUS_DEFAULT, SystemStatus.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Input}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Input> getInputSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Input>)getSerializer(INPUT_CLASS, INPUT_DEFAULT, Input.class);
    }
    
    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Output}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Output> getOutputSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Output>)getSerializer(OUTPUT_CLASS, OUTPUT_DEFAULT, Output.class);
    }
    
    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Keypad[]}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Keypad[]> getKeypadsSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Keypad[]>)getSerializer(KEYPADS_CLASS, KEYPADS_DEFAULT, Keypads.class);
    }
    
    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Reader}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Reader> getReaderSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Reader>)getSerializer(READER_CLASS, READER_DEFAULT, Reader.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Reader[]}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Reader[]> getReadersSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Reader[]>)getSerializer(READERS_CLASS, READERS_DEFAULT, Readers.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.ParametersEnablings}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.ParametersEnablings> getParametersEnablingsSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.ParametersEnablings>)getSerializer(PARAMETERS_ENABLINGS_CLASS, PARAMETERS_ENABLINGS_DEFAULT, ParametersEnablings.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Command[]}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Command[]> getCommandsSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Command[]>)getSerializer(COMMANDS_CLASS, COMMANDS_DEFAULT, Commands.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.DayClassCommands}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.DayClassCommands> getDayClassCommandsSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.DayClassCommands>)getSerializer(DAY_CLASS_COMMANDS_CLASS, DAY_CLASS_COMMANDS_DEFAULT, DayClassCommands.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.TimeProgrammer}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.TimeProgrammer> getTimeProgrammerSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.TimeProgrammer>)getSerializer(TIME_PROGRAMMER_CLASS, TIME_PROGRAMMER_DEFAULT, TimeProgrammer.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.PhoneParameters}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.PhoneParameters> getPhoneParametersSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.PhoneParameters>)getSerializer(PHONE_PARAMETERS_CLASS, PHONE_PARAMETERS_DEFAULT, PhoneParameters.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.PSTNGSM}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.PSTNGSM> getPSTNGSMSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.PSTNGSM>)getSerializer(PSTN_GSM_CLASS, PSTN_GSM_DEFAULT, PSTNGSM.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.PhoneNumber}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.PhoneNumber> getPhoneNumberSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.PhoneNumber>)getSerializer(PHONE_NUMBER_CLASS, PHONE_NUMBER_DEFAULT, PhoneNumber.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.PhoneNumbersSendingCodes}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.PhoneNumbersSendingCodes> getPhoneNumbersSendingCodesSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.PhoneNumbersSendingCodes>)getSerializer(PHONE_NUMBERS_SENDING_CODES_CLASS, PHONE_NUMBERS_SENDING_CODES_DEFAULT, PhoneNumbersSendingCodes.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.SMS}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.SMS> getSMSSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.SMS>)getSerializer(SMS_CLASS, SMS_DEFAULT, SMS.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.SMSs}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.SMSs> getSMSsSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.SMSs>)getSerializer(SMSs_CLASS, SMSs_DEFAULT, SMSs.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.SingleSMS}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.SingleSMS> getSingleSMSSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.SingleSMS>)getSerializer(SINGLE_SMS_CLASS, SINGLE_SMS_DEFAULT, SingleSMS.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.C200bParameters}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.C200bParameters> getC200bParametersSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.C200bParameters>)getSerializer(C200B_PARAMETERS_CLASS, C200B_PARAMETERS_DEFAULT, C200bParameters.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.PartitionArming}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.PartitionArming> getPartitionArmingSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.PartitionArming>)getSerializer(PARTITION_ARMING_CLASS, PARTITION_ARMING_DEFAULT, PartitionArming.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.EnableDisableUser}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.EnableDisableUser> getEnableDisableUserSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.EnableDisableUser>)getSerializer(ENABLE_DISABLE_USER_CLASS, ENABLE_DISABLE_USER_DEFAULT, EnableDisableUser.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.ExcludeIncludeInput}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.ExcludeIncludeInput> getExcludeIncludeInputSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.ExcludeIncludeInput>)getSerializer(EXCLUDE_INCLUDE_INPUT_CLASS, EXCLUDE_INCLUDE_INPUT_DEFAULT, ExcludeIncludeInput.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Credential}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Credential> getUserSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Credential>)getSerializer(USER_CLASS, USER_DEFAULT, User.class);

    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Credential}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Credential> getKeySerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Credential>)getSerializer(KEY_CLASS, KEY_DEFAULT, Key.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.SingleCredential}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.SingleCredential> getSingleUserSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.SingleCredential>)getSerializer(SINGLE_USER_CLASS, SINGLE_USER_DEFAULT, SingleUser.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.SingleCredential}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.SingleCredential> getSingleKeySerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.SingleCredential>)getSerializer(SINGLE_KEY_CLASS, SINGLE_KEY_DEFAULT, SingleKey.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Keypad}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Keypad> getKeypadSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Keypad>)getSerializer(KEYPAD_CLASS, KEYPAD_DEFAULT, Keypad.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.SingleKeypad}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.SingleKeypad> getSingleKeypadSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.SingleKeypad>)getSerializer(SINGLE_KEYPAD_CLASS, SINGLE_KEYPAD_DEFAULT, SingleKeypad.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.Login}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.Login> getLoginSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.Login>)getSerializer(LOGIN_CLASS, LOGIN_DEFAULT, Login.class);
    }

    /**
     * Returns the (possibly overridden, via the {@code Properties} passed to
     * {@link #getFactory()}) serializer for {@link org.paternostro.elkromm.dto.UserEnablings}.
     *
     * @return the configured serializer
     */
    @SuppressWarnings("unchecked")
    public ElkrommSerializer<org.paternostro.elkromm.dto.UserEnablings> getUserEnablingsSerializer()
    {
        return (ElkrommSerializer<org.paternostro.elkromm.dto.UserEnablings>)getSerializer(USER_ENABLINGS_CLASS, USER_ENABLINGS_DEFAULT, UserEnablings.class);
    }

    /**
     * Returns the (possibly overridden) {@link PacketQueue} implementation
     * used to buffer outgoing/incoming packets.
     *
     * @return the configured packet queue
     */
    public PacketQueue getPacketQueue()
    {
        PacketQueue retval = null;
        String      className = properties.getProperty(PACKET_QUEUE_CLASS, PACKET_QUEUE_DEFAULT);

        try {
            retval = (PacketQueue)Class.forName(className).newInstance();
        } catch (ClassNotFoundException e) {
            logger.warn("Class " + className + " not found, using defaults", e);
            retval = new PacketQueueImpl();
        } catch (InstantiationException e) {
            logger.warn("Class " + className + " instantiation error, using defaults", e);
            retval = new PacketQueueImpl();
        } catch (IllegalAccessException e) {
            logger.warn("Class " + className + " instantiation error, using defaults", e);
            retval = new PacketQueueImpl();
        } catch (ClassCastException e) {
            logger.warn("Cannot cast class " + className + " to ElkrommFactory, using defaults", e);
            retval = new PacketQueueImpl();
        }

        return retval;
    }
}

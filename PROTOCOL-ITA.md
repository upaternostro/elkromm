# Analisi protocollo Elkron Hi-Connect

## Indice

* [Premessa](#premessa)
* [Framing e comandi](#framing-e-comandi)
* [Tipologie di comando](#tipologie-di-comando)
* [Comandi riconosciuti](#comandi-riconosciuti)
* [Settori](#settori) aka "Aree e settori"
* [Utenti](#utenti)
* [Chiavi](#chiavi)
* [Parametri](#parametri)
* [Numeri telefonici](#numeri-telefonici)
* [Parametri telefonici](#parametri-telefonici)
* [PSTN GSM](#pstn-gsm)
* [SMS](#sms)
* [C200B](#c200b) aka "Eventi"
* [Time programmer e Day class commands](#time-programmer-e-day-class-commands)
* [Blocco B](#blocco-b) aka "Espansioni" aka "Nodi"
* [Keypads](#keypads)
* [Readers](#readers)
* [Keypad programming](#keypad-programming)
* [Ringraziamenti](#ringraziamenti)

## Premessa

Il presente studio si basa sui seguenti requisiti:

* utilizzo Hi-Connect v3.30 / 3.70;
* utilizzo di una centrale MP-508 v03.01;
* codice impianto 55555555 (default);
* codice installatore 000000 (default);
* connessione diretta ad IP.

**Convenzioni**: ogni offset è 0-based ed espresso in esadecimale (prefisso `0x`, minuscolo); dimensioni e conteggi sono decimali. Fanno eccezione gli offset degli stream catturati (colonne *Offset TX* / *Offset RX*), che sono posizioni nello stream stampate su 8 cifre esadecimali, come in un dump.

## Framing e comandi

Il colloquio avviene sulla porta TCP 8030.  
Quando si apre il sistema in gestione, Hi-Connect apre una socket TCP verso l`IP/port indicati.  
Nel seguito viene dettagliata la conversazione (al netto dei pacchetti classici del TCP).

Tenere presente il significato dei seguenti codici ASCII:  
0x01: SOH (start of heading)  
0x03: ETX (end of text)  
0x06: ACK (acknowledge)  
0x11: DC1 (device control 1, che è il carattere di escape: dentro un pacchetto, tra SOH ed ETX, viene messo prima di ogni 0x03 e prima di ogni 0x11 (che quindi si raddoppia) in entrambe le direzioni, e anche prima di ogni 0x01 nei pacchetti Hi-Connect → centrale, mentre nei pacchetti centrale → Hi-Connect lo 0x01 viaggia così com'è; non viene conteggiato nei checksum di blocco, né in quello di pacchetto, né nelle lunghezze dei dati, evidentemente aggiunto subito prima di sparare il pacchetto on the wire. ATTENZIONE: nella comunicazione Hi-Connect → centrale si fa escape sia di 0x03 che di 0x01, pena un NAK da parte della centrale)
0x15: NAK (negative acknowledge)  
0x16: SYN (synchronous idle)

La conversazione origina sempre dal software Hi-Connect, la centrale è slave e risponde ai comandi ricevuti. Dato che l’hardware della centrale non è particolarmente performante, è bene introdurre dei delay (sleep di qualche centinaio di millisecondi) tra invio e tentativo di ricezione, o gestire l’eventuale mancanza dei dati.

I pacchetti possono essere distinti in due tipi:

1. pacchetti che non contengono dati;
2. pacchetti che contengono dati.

Entrambi possono essere inviati da tutti e due gli interlocutori, in base alle necessità del colloquio. Un interlocutore può inviare anche due pacchetti consecutivi.

I pacchetti che non contengono dati sono tipicamente costituiti da un solo byte. Si osservano particolarmente nelle risposte della centrale al software Hi-Connect. Sono stati osservati i seguenti pacchetti:

* 0x06 (ACK)
* 0x15 (NAK)
* 0x16 (SYN)

I pacchetti contenenti dati sono così strutturati:  
` `  

Offset	| Valore	| Significato
--------|---------------|------------
0x00	| 0x01		| SOH
0x01	| 0x55		| Prime due cifre BCD del codice impianto
0x02	| 0x55		| Terza e quarta cifra BCD del codice impianto
0x03	| (variabile)	| numero dei pacchetti costituenti la sequenza (base 0)
0x04	| (variabile)	| progressivo del pacchetto nella sequenza (base 0)
0x05	| (variabile)	| lunghezza dei dati inviati (max 140 (0x8c) byte di dati, al netto degli escape)
0x06	| 0x00		| ??? costante?
0x07	| (variabile)	| comando
0x08 → n	| (variabile)	| dati trasmessi (possono essere assenti se il byte di posizione 0x05 vale zero)
n+1 → n+2	| (variabile)	| checksum big endian del pacchetto calcolato in modo che la somma di tutti i byte dall'offset 0x01 a n (quindi escludendo il SOH iniziale), sommato a questo checksum, fornisca 0x10000. In altre parole, il checksum è `0x10000 – SUM(offset1... offsetn)`
n+3	| 0x03		| ETX

Nota: il byte 0x03 e 0x04 valgono entrambi 0x00 se la risposta è contenuta in un solo pacchetto (max 140 (0x8c) byte di dati, al netto degli escape). Se viceversa i dati da trasmettere eccedono il massimo indicato, la risposta viene spezzata in più pacchetti, il byte 0x03 viene valorizzato con l'indice dl pacchetto massimo e il byte 0x04 con l'indice del pacchetto corrente (base 0). In altre parole, se la risposta è spezzata in 3 pacchetti, il byte 0x03 vale 0x02 ed il byte 0x04 rispettivamente 0x00, 0x01 e 0x02 per il primo, secondo e terzo pacchetto. Il ricevitore conferma la ricezione di ogni frammento con un pacchetto di tipo 0x65 (SEND).

## Tipologie di comando

Escludendo i pacchetti di controllo a byte singolo (SYN/ACK/NAK), i comandi applicativi si distinguono in:

* **Controllo sessione**: apertura, mantenimento e chiusura della connessione applicativa (HELLO, LOGIN, SEND, LOGOUT); non legge né scrive dati di configurazione.
* **Lettura**: il client invia il codice senza dati (salvo eventuali parametri di richiesta), la centrale risponde con SYN seguito dal primo pacchetto dati con lo stesso codice comando, il client invia SEND e la centrale risponde SYN seguito dal secondo pacchetto se presente, e così via.
* **Azione**: il client invia il codice con pochi byte di dati che rappresentano un comando puntuale e immediato (es. armare un settore, escludere un ingresso, abilitare un utente); la centrale risponde solo con SYN, senza restituire un pacchetto dati.
* **Scrittura**: il client invia il codice comando con l'intero blocco dati, suddividendolo in pacchetti se la dimensione dei dati supera i 140 byte, (strutturalmente analogo a quanto restituito dalla corrispondente lettura); la centrale risponde con SYN ed il client procede con l'invio del pcchetto successivo e così via.
* **Scrittura singola istanza**: il client invia il codice comando con l'indice dell'elemento all'interno del proprio array (es. l'i-esimo utente, tastiera, lettore, chiave, SMS, day class) seguito dai soli dati di quell'istanza; la centrale risponde con SYN. A differenza della scrittura di blocco, non richiede di ritrasmettere l'intero array e non presenta il checksum di blocco. Nota: alcuni oggetti (ad es. [Espansioni](#blocco-b)) hanno l'indice al loro interno, quindi non viene aggiunto un ulteriore indice in vetta al pacchetto.


## Comandi riconosciuti

Comando	| Tipo	| Significato	| Dati		| Risposta centrale	| Note
--------|-------|---------------|---------------|-----------------------|-------
0x60	| Controllo sessione	| HELLO		| nessuno	| 0x06 (ACK)	
0x49	| Controllo sessione	| LOGIN		| codice impianto e codice installatore in BCD (rispettivamente 4 + 3 byte)	| 0x06 (ACK)	
0x65	| Controllo sessione	| SEND		| nessuno	| 0x16 (SYN) se non deve inviare nulla	| Hp: richiesta di invio dati
 |	|	| 		| oppure	| oppure
 |	|	| 		| 0x16 (SYN) + successivo pacchetto dati		| pacchetti dati successivi al primo
 |	|	|		|		| ipotesi: eventi?
0x62	| Lettura	| ADDRESSES	| nessuno	| 0x16 (SYN) + pacchetto dati 0x62 contente il numero di tastiere (1 byte), i loro indirizzi (1 byte l'uno), il numero di lettori (1 byte), i loro indirizzi (1 byte l'uno), il numero di espansioni (1 byte) ed i loro indirizzi (1 byte l'uno)	| indirizzi delle periferiche
0x50	| Lettura	| CHECKSUM	| nessuno	| 0x16 (SYN) + pacchetto dati 0x50 13 long word (32 bit) dati di checksum big endian, rispettivamente: nodi, tastiere, inseritori, sistema, programmatore orario, aree settori, com tel, num tel, eventi, sms, pstn gsm, utenti, chiavi. Nota: i checksum sono contenuti nei rispettivi payload.	| Hi-Connect usa questo comando per capire velocemente se c'è un disallineamento tra la configurazione del pannello e quella memorizzata nell'applicativo.
0x84	| Lettura	| INPUT STATUS	| nessuno	| 0x16 (SYN) + pacchetto dati 0x84 con un byte per ogni ingresso attivo (in ordine di indirizzo?). Il byte vale 0x00 se l'ingresso è chiuso, 0x02 se l'ingresso è aperto, 0x10 se l’ingresso è escluso, 0x04 in caso di memoria di allarme, ...	| Vedi ElkrommFacade.InpuStatus
0x63	| Controllo sessione	| LOGOUT	| nessuno	| 0x16 (SYN)	
0x55	| Lettura	| AREE & SETTORI	| nessuno	| 0x16 (SYN) + pacchetto dati 0x55, vedi [Settori](#settori)	| Questo ed i successivi 3 comandi (UTENTI, CHIAVI, PARAMETERS & ENABLINGS) coprono il “blocco A”, che a differenza del “blocco B” non esiste come comando singolo
0x5b	| Lettura	| UTENTI	| nessuno	| 0x16 (SYN) + pacchetto dati 0x5b, vedi [Utenti](#utenti)	
0x5c	| Lettura	| CHIAVI	| nessuno	| 0x16 (SYN) + pacchetto dati 0x5c, vedi [Chiavi](#chiavi)	
0x26	| Lettura	| PARAMETERS & ENABLINGS	| nessuno	| 0x16 (SYN) + pacchetto dati 0x84, vedi [Parametri](#parametri)	
0x80	| Lettura	| SYSTEM STATUS	| nessuno	| 0x16 (SYN) + pacchetto dati 0x80 con un singolo byte di dati, 1 bit ogni settore, LSB = settore 1	
0x81	| Azione	| ARM/DISARM SYSTEM	| due byte di dati, 1 bit ogni settore, LSB = settore 1, in caso di attivazione i due byte sono uguali (ad es. 0x02 + 0x02 per armare il settore 2), mentre in caso di disattivazione il primo indica il settore, il secondo vale 0x00. È possibile attivare/disattivare oiù settori contemporaneamente effettuando l'OR logico dei bit che rappsentano i settori, ad es. 0xFF 0x00 per disattivare tutto.	| 0x16 (SYN)	
0x96	| Scrittura	| WRITE PARAMETERS & ENABLINGS	| vedi dati di 0x26, [Parametri](#parametri). Attenzione: ESCAPE con 0x11 anche di 0x01	| 0x16 (SYN)	
0x95	| Scrittura singola istanza	| SCRITTURA UTENTE	| Progressivo utente incrementato di 1 + aree + settori + nome (24 byte)	| 0x16 (SYN)
0xe7	| Scrittura	| MODIFICA NUMERI TELEFONICI	| pacchetto dati 0xe7, vedi [Numeri telefonici](#numeri-telefonici)	| 0x16 (SYN)	
0x51	| Lettura	| EXPANSIONS	| nessuno	| 0x16 (SYN) + pacchetto dati 0x51, vedi [Blocco B](#blocco-b)	| Aka Blocco B aka Nodi
0x83	| Azione	| EXCLUDE/INCLUDE INPUT	| due byte di dati, il primo indica il numero di ingresso, il secondo vale 0x01 (attenzione all’escape) per escludere l’ingresso, 0x00 per includerlo	| 0x16 (SYN)	| ATTENZIONE: qui la semantica è invertita dato che 0x01 = TRUE significa EXCLUDE, cioè disattivare l'ingresso, mentre 0x00 = FALSE significa INCLUDE
0x87	| Lettura	| USER STATUS	| nessuno	| 0x16 (SYN) + pacchetto dati 0x87 contenente 4 byte di dati con i flag che indicano l’attivazione degli utenti. Il primo byte contiene nell’MSB (0x80) lo stato dell’utente 0 (TECNICO), nel bit immediatamente successivo (0x40) lo stato dell’utente 1 (MASTER) e così via per gli altri bit. Il secondo byte indica gli stati degli utenti 8-15, il terzo 16-23 e l’ultimo 24-31	
0x88	| Azione	| ENABLE/DISABLE USER	| due byte di dati, il primo indica il numero di utente (base 1 = TECNICO), il secondo vale 0x01 (attenzione all’escape) per attivare l’utente, 0x00 per disattivarlo	| 0x16 (SYN)	
0x57	| Lettura	| PHONE NUMBERS	| nessuno	| 0x16 (SYN) + pacchetto dati 0x57, vedi [Numeri telefonici](#numeri-telefonici)
0x56	| Lettura	| PHONE PARAMETERS	| nessuno	| 0x16 (SYN) + pacchetto dati 0x56, vedi [Parametri telefonici](#parametri-telefonici)
0x5a	| Lettura	| PSTN GSM	| nessuno	| 0x16 (SYN) + pacchetto dati 0x5a, vedi [PSTN GSM](#pstn-gsm)
0x59	| Lettura	| SMS	| nessuno	| 0x16 (SYN) + pacchetto dati 0x59, vedi [SMS](#sms)	| vedi anche 0xa0 SMS PROGRAMMING per la scrittura del singolo SMS
0x58	| Lettura	| C200B	| nessuno	| 0x16 (SYN) + pacchetto dati 0x58, vedi [C200B](#c200b)
0x54	| Lettura	| TIME PROGRAMMER	| nessuno	| 0x16 (SYN) + pacchetto dati 0x54, vedi [Time programmer e Day class commands](#time-programmer-e-day-class-commands)
0x8b	| Lettura (ipotesi)	| KEY STATUS	| TBD	| TBD	| packetClass non implementata (FIXME nel codice); ipotesi basata sull'analogia col naming di INPUT/SYSTEM/USER STATUS
0x70	| Lettura (ipotesi)	| EVENT LOG	| TBD	| TBD	| packetClass non implementata (FIXME nel codice) — lettura log
0x91	| Scrittura singola istanza	| EXPANSION PROGRAMMING	| TBD	| TBD	| packetClass non implementata (FIXME nel codice)
0xe1	| Scrittura	| SET EXPANSIONS	| pacchetti dati 0xe1 con tutte le espansioni, stesso payload del comando di lettura 0x51, vedi [Blocco B](#blocco-b)	| 0x16 (SYN)	| packetClass: `SetExpansions`; scrittura a blocco di tutte le espansioni, compresa l'unità integrata nella centrale. Esposta da `ElkrommFacade.setExpansions()`; gestita dall'emulatore, non ancora inviata dalla libreria a una centrale reale
0xe2	| Scrittura	| SET KEYPADS	| pacchetti dati 0xe2 con tutte le tastiere, stesso payload del comando di lettura 0x52, vedi [Keypads](#keypads)	| 0x16 (SYN)	| packetClass: `SetKeypads`; scrittura a blocco di tutte le tastiere. Esposta da `ElkrommFacade.setKeypads()`; gestita dall'emulatore, non ancora inviata dalla libreria a una centrale reale
0xe4	| Scrittura	| SET TIME PROGRAMMER	| pacchetto 131 byte, vedi [Time programmer e Day class commands](#time-programmer-e-day-class-commands)	| 0x16 (SYN)	| packetClass: `SetTimeProgrammer`
0xe5	| Scrittura	| SET PARTITIONS AND AREAS	| TBD	| TBD	| packetClass: `SetAreasAndPartitions`, mai documentata
0xe6	| Scrittura	| SET PHONE PARAMETERS	| pacchetto 20 byte, vedi [Parametri telefonici](#parametri-telefonici)	| 0x16 (SYN)	| packetClass: `SetPhoneParameters`
0xe8	| Scrittura	| SET C200B	| pacchetto 168 byte, vedi [C200B](#c200b)	| 0x16 (SYN)	| packetClass: `SetC200bParameters`
0xe9	| Scrittura	| SET SMS	| TBD	| TBD	| packetClass: `SetSMS`, mai documentata
0xea	| Scrittura	| SET PSTN GSM	| pacchetto 21 byte, vedi [PSTN GSM](#pstn-gsm)	| 0x16 (SYN)	| packetClass: `SetPSTNGSM`
0xeb	| Scrittura	| SET USERS	| TBD	| TBD	| packetClass: `SetUsers`, mai documentata
0xec	| Scrittura	| SET KEYS	| TBD	| TBD	| packetClass: `SetKeys`, mai documentata
0xa0	| Scrittura singola istanza	| SMS PROGRAMMING	| indice `SMSIndex` + testo ASCII, vedi [SMS](#sms)	| 0x16 (SYN)	| packetClass: `SMSProgramming`. Confermato via `ElkrommFacadeImpl.setSMS()`, DTO `SingleSMS`(index: `SMSIndex`, `SMS`), pienamente raggiungibile dalla facade pubblica
0x92	| Scrittura singola istanza	| KEYPAD PROGRAMMING	| TBD	| TBD	| packetClass: `KeypadProgramming`, vedi [Keypad programming](#keypad-programming) (dati presenti, codice comando non ancora collegato nel documento). Confermato via `ElkrommFacadeImpl.setKeypad()`, DTO `SingleKeypad`(index, `Keypad`), pienamente raggiungibile dalla facade pubblica
0x52	| Lettura	| KEYPADS	| TBD	| TBD	| packetClass: `Keypads`, vedi [Keypads](#keypads) (dati presenti, codice comando non ancora collegato)
0x53	| Lettura	| READERS	| TBD	| TBD	| packetClass: `Readers`, mai documentata
0x93	| Scrittura singola istanza	| READER PROGRAMMING	| TBD	| TBD	| packetClass: `Reader`, mai documentata. Raggiungibile via `ElkrommFacadeImpl.setReader()`, ma marcato `// FIXME: da provare!?!?` nel codice — implementato ma **non verificato**. Nota: qui l'indice è implicito nel campo `address` del DTO `Reader` stesso, non c'è un wrapper `SingleReader` separato
0xa3	| Scrittura singola istanza	| KEY PROGRAMMING	| indice + dati `Key` (nome, specializzazione)	| 0x16 (SYN)	| packetClass: `KeyProgramming`. Confermato da DTO `SingleCredential`(index, `Key`)
0xe3	| Scrittura	| SET READERS	| TBD	| TBD	| packetClass: `SetReaders`, mai documentata
0xa1	| Scrittura singola istanza	| DAY CLASS CMDS	| lista `Command[]` per la day class, vedi [Time programmer e Day class commands](#time-programmer-e-day-class-commands)	| 0x16 (SYN)	| packetClass: `DayClassCommands`. Confermato via `ElkrommFacadeImpl.setDayClassCommands()`, pienamente raggiungibile dalla facade pubblica — qui l'"istanza" è la classe giorno stessa (`DayClass`: WORKING_DAY/PRE_HOLIDAY/HOLIDAY), non un indice numerico in un array



La centrale risponde con 0x06 (ACK) solo fintanto che non sia stato effettuato il login, compreso il pacchetto di login stesso. Hi-Connect quindi invia un SEND dopo il login per verificare che la risposta sia 0x16 (SYN). L'intera procedura di login è quindi costituita da tre pacchetti: HELLO, LOGIN, SEND. Se si invia il LOGIN senza HELLO, si ottiene in risposta 0x15 (NAK).

Il software Hi-Connect continua ad inviare pacchetti di tipo SEND anche mentre è in idle (uno ogni 500 ms). Da tentativi empirici, è bene che questi pacchetti vengano inviati, altrimenti ad un certo punto la centrale inizia a rispondere NAK anche ai pacchetti corretti. Hp.: keepalive? Nota: se si effettua la sequenza di login prima di ogni comando, seguita dalla logout, non è necessario inviare keepalive e la socket può addirittura essere chiusa e riaperta al comando successivo. Questo ovviamente comporta un rallentamento nell'interazione, ma garantisce che non ci siano disallineamenti di sorta tra centrale e client (che sono stati osservati nonostante i keepalive).

La centrale risponde con 0x15 (NAK) nel caso in cui il pacchetto inviato da Hi-Connect contenga un checksum errato, o a fronte di altri errori (ad es. login non effettuato, sequenza di login errata).

Stream catturato (semplice sessione con connessione e refresh stato ingressi):

Offset TX	| Trasmissione	| Offset RX	| Ricezione	| Significato
----------------|---------------|---------------|---------------|------------
00000000	| 01 55 55 00 00 00 00 60 fe f6 03	| 	| 	| HELLO
	| 	| 00000000	| 06	| ACK
0000000B	| 01 55 55 00 00 07 00 49 **55 55 55 55 00 00 00** fd b2 03	| 	| 	| LOGIN
	| 	| 00000001	| 06	| ACK
0000001D	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000002	| 16	| SYN
00000028	| 01 55 55 00 00 00 00 62 fe f4 03	| 	| 	| ADDRESSES
	| 	| 00000003	| 16	| SYN
	| 	| 00000004	| 01 55 55 00 00 06 00 62 **01 01 00 02 01 02** fe e7 03	| ADDRESSES
00000033	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000015	| 16	| SYN
0000003E	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000016	| 16	| SYN
00000049	| 01 55 55 00 00 00 00 50 ff 06 03	| 	| 	| CHECKSUM
	| 	| 00000017	| 16	| SYN
	|	|  00000018	| 01 55 55 00 00 34 00 50 **ff ff 44 48 ff ff f1 64 00 00 00 00 ff ff fd 8e ff ff ff be ff ff df fb ff ff fe 27 ff ff 2b b5 ff ff 78 86 ff fe d0 49 ff ff fb eb ff ff 94 93 ff ff 9a a0** d7 85 03	| CHECKSUM
00000054	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000057	| 16	| SYN
0000005F	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000058	| 16	| SYN
0000006A	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000059	| 16	| SYN
00000075	| 01 55 55 00 00 00 00 84 fe d2 03	| 	| 	| INPUT STATUS
	| 	| 0000005A	| 16	| SYN
	| 	| 0000005B	| 01 55 55 00 00 16 00 84 00 **00 00 00 10 04 02 02 02 02 02 02 02 02 02 02 00 00 00 00 00 00** fe 94 03                          	| INPUT STATUS
00000080	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 0000006F	| 16	| SYN
*...omissis...* | *(serie di SEND)*
000001B4	| 01 55 55 00 00 00 00 63 fe f3 03	| 	| 	| LOGOUT
	| 	| 0000008B	| 16	| SYN

## Settori

Riporta i dati delle aree (opzionali) e dei settori (aka partizioni).

### Cattura stream

Porzione di stream relativo alla lettura dei settori:  

Offset TX	| Trasmissione	| Offset RX	| Ricezione	| Significato
----------------|---------------|---------------|---------------|------------
000000C6	| 01 55 55 00 00 00 00 55 ff 11 01 03	| 	| 	| AREE & SETTORI
	| 	| 00000012	| 16	| SYN
	| 	| 00000013	| 01 55 55 02 00 8c 00 55 **00 01 00 00 00 2e 2e 2e 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 04 0c 11 03 00 1e 00 1e 00 1e 00 1e 00 00 00 00 00 00 00 00 00 1e 00 1e 00 1e 00 1e 00 00 00 00 00 00 00 00 43 41 53 41** f2 4f 03	
000000D2	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 000000AC	| 16	| SYN
	| 	| 000000AD	| 01 55 55 02 01 8c 00 55 **00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 47 41 52 41 47 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 46 49 4e 45 53 54 52 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 50 45 52 53 49 41 4e 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 2e 2e 2e 20 20 20 20 20  20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20** f1 c0 03	
000000DD	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 144	| 16	| SYN
	| 	| 145	| 01 55 55 02 02 35 00 55 **2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 ff ff e0 b6** f4 c0 03	
000000E8	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 185	| 16	| SYN

### Struttura payload

Definizione del payload "Aree e settori":  
` `  

Offset	| Significato	| Note
--------|---------------|-----
0x00	| Numero di aree	| Può valere zero se non sono utilizzate
0x01-0x04	| Bitmask settori assegnati all'area	| LSB = settore 1, un byte ogni area
0x05-0x1c	| Nome prima area	|
0x1d-0x34	| Nome seconda area	|
0x35-0x4c	| Nome terza area	|
0x4d-0x64	| Nome quarta area	|
0x65	| Numero di settori	|
0x66	| Bitmask self exclusion	| LSB = settore 1. Un settore non può essere contemporaneamente self exclusion e arming block. Per default, i settori hanno entrambi i flag a zero.
0x67	| Bitmask arming block	| LSB = settore 1
0x68-0x77 | Entry delay	| 2 byte per settore (partendo da 0x68-0x69 per settore 1 e così via), big endian; in pratica solo il byte basso è diverso da zero, e assume uno dei valori elencati sotto la tabella
0x78-0x87 | Exit delay	| 2 byte per settore (partendo da 0x78-0x79 per settore 1 e così via), big endian; stessi valori dell'entry delay
0x88-0x9f	| Nome del primo settore	|
0xa0-0xb7	| Nome del secondo settore	|
0xb8-0xcf	| Nome del terzo settore	|
0xd0-0xe7	| Nome del quarto settore	|
0xe8-0xff	| Nome del quinto settore	|
0x100-0x117	| Nome del sesto settore	|
0x118-0x12f	| Nome del settimo settore	|
0x130-0x147	| Nome del ottavo settore	|
0x148	| ?	| Il serializer lo azzera esplicitamente in scrittura (`data[328] = 0; // ???`); stessa firma degli altri byte "di stato" già documentati (vedi [Input](#input)) — sospetto contenuto dinamico non gestito dal client, non ancora identificato ma incluso nel checksum
0x149-0x14c	| Checksum blocco	|

I tempi di ingresso e di uscita assumono uno di questi valori grezzi (la libreria li mappa su `Partition.EntryExitDelay`): `0x00` = disabilitato (allarme immediato), `0x0a` = 10 s, `0x14` = 20 s, `0x1e` = 30 s, `0x3c` = 60 s, `0x5a` = 90 s e `0xe6` (230) = cinque minuti: quest'ultimo **non** è il numero di secondi. Sono gli unici valori impostabili, sia dalla tastiera sia da Hi-Connect.

` `  
` `  

### Esempio payload

Esempio di cattura dati settori:  

`00 # numero di aree (max 4)`  
`01 00 00 00 # settori assegnati alle 4 aree (bit mask, un byte per ogni area)`  
`2e 2e 2e 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 # 24 bytes, nomi delle aree`  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20`   
`04 # numero di settori (max 8)`  
`0c # tipo (self exclusion, bitmask) Se bit a 1 self excl`  
*`11`* `03 # tipo (arming block, bitmask) Se bit a 1 arming block`  
`00 1e 00 1e 00 1e 00 1e 00 00 00 00 00 00 00 00 # Entry/Exit delay 16 byte, 2 per settore, big endian`  
`00 1e 00 1e 00 1e 00 1e 00 00 00 00 00 00 00 00 # Entry/Exit delay 16 byte, 2 per settore, big endian`  
`43 41 53 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 # 24 bytes, nomi dei settori. CASA`  
`47 41 52 41 47 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 # GARAGE`  
`46 49 4e 45 53 54 52 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 # FINESTRE`  
`50 45 52 53 49 41 4e 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 # PERSIANE`  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`20 `  
`ff ff e0 b6 # Checksum blocco`  

Altro esempio:  

`00 01 00 00 00`  
`2e 2e 2e 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00`  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20`  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20`  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20`  
`02 00` *`11`* `03 `  
`00 00 00 1e 00 00 00 00 00 00 00 00 00 00 00 00 `  
`00 00 00 1e 00 00 00 00 00 00 00 00 00 00 00 00`  
`43 41 53 41 f3 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00` Quell'F3 sebra essere un intruso  
`47 41 52 41 47 45 00 00 00 00 00  00 00 00 00 00 00 00 00 00 00 00 00 00`  
`2e 2e 2e  20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20`  
`2e 2e 2e 20 20 20 20 20 20 20 20  20 20 20 20 20 20 20 20 20 20 20 20 20`  
`2e 2e 2e  20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20`  
`2e 2e 2e 20 20 20 20 20 20 20 20  20 20 20 20 20 20 20 20 20 20 20 20 20`  
`2e 2e 2e 20 20  20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20`  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20  20 20 20 20 20 20 20 20 20 20 20`  
`00`  
`ff ff df fb`

## Utenti

Lettura degli utenti.

### Cattura stream

Porzione di stream relativo alla lettura degli utenti:

Offset TX	| Trasmissione	| Offset RX	| Ricezione	| Significato
----------------|---------------|---------------|---------------|------------
000001E0	| 01 55 55 00 00 00 00 5b fe fb 03	| 	| 	| UTENTI
	| 	| 0000007C	| 16	| SYN
	| 	| 0000007D	| 01 55 55 05 00 8c 00 5b **00 ff 54 45 43 4e 49 43 4f 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 02 ff 4d 41 53 54 45 52 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 0f 55 47 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 0f 41 4e 4e 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20** ed fc 03	
000001EB	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000114	| 16	| SYN
	| 	| 00000115	| 01 55 55 05 01 8c 00 5b **20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20** ed 52 03	
000001F6	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 000001AC	| 16	| SYN
	| 	| 000001AD	| 01 55 55 05 02 8c 00 5b **20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e** ed 74 03	
00000201	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000244	| 16	| SYN
	| 	| 00000245	| 01 55 55 05 11 03 8c 00 5b **2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20** ed 42 03	
0000020C	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 000002DD	| 16	| SYN
	| 	| 000002DE	| 01 55 55 05 04 8c 00 5b **20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20** ed 4f 03	
00000217	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000375	| 16	| SYN
	| 	| 00000376	| 01 55 55 05 05 88 00 5b **20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 9d d4** ed 83 03	

### Struttura payload

Definizione del payload "Utenti" — 26 byte per utente (`Credential.CREDENTIAL_SIZE`), 32 utenti consecutivi (`MAX_CREDENTIALS`) + 4 byte di checksum finale. Per ogni utente si ha:

Offset (relativo all'utente)	| Significato	| Note
--------|---------------|-----
0x00	| Abilitazione	| Bitmask `Credential.Enabling`: bit 0 (0x01) = abilitato, bit 1 (0x02) = sempre abilitato, 0 = disabilitato; i due bit possono essere attivi insieme (0x03)
0x01	| Partizioni associate	| Bitmask, LSB = partizione 1
0x02-0x19	| Nome	| 24 byte

ATTENIONE: lo stato di abilitazione dell'utente **NON** implica che l'utente non possa accedere alla tastiera per attivare/disattivare l'allarme, in quanto per la login su tastiera fa fede lo stato riportato dal comanzo 0x87 (ed eventualmente modificato con 0x88). Il byte di abilitazione qui vale sempre 0x00 per gli utenti non di sistema.

### Esempio payload

Dati utenti:

`00 ff # Abilitazione (1 byte) + settori associati`  
`54 45 43 4e 49 43 4f 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 # TECNICO (24 byte)`  
`02 ff # 0x02 = sempre abilitato`  
`4d 41 53 54 45 52 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 # MASTER`  
`00 0f `  
`55 47 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 # UGO`  
`00 0f `  
`41 4e 4e 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 # ANNA`  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 # ...`  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00`  
`ff ff 9d d4 # Checksum blocco`

## Chiavi

Dati delle chiavi (inseritori).

### Cattura stream

Porzione di stream relativo alla lettura delle chiavi:

Offset TX	| Trasmissione	| Offset RX	| Ricezione	| Significato
----------------|---------------|---------------|---------------|------------
000001B4	| 01 55 55 00 00 00 00 5c fe fa 03	| 	| 	| CHIAVI
	| 	| 00000078	| 16	| SYN
	| 	| 00000079	| 01 55 55 05 00 8c 00 5c **00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20** ed 67 03	
000001BF	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000110	| 16	| SYN
	| 	| 00000111	| 01 55 55 05 01 8c 00 5c **20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20** ed 51 03	
000001CA	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 000001A8	| 16	| SYN
	| 	| 000001A9	| 01 55 55 05 02 8c 00 5c **20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e** ed 73 03	
000001D5	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000240	| 16	| SYN
	| 	| 00000241	| 01 55 55 05 11 03 8c 00 5c **2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20** ed 41 03	
000001E0	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 000002D9	| 16	| SYN
	| 	| 000002DA	| 01 55 55 05 04 8c 00 5c **20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20** ed 4e 03	
000001EB	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000371	| 16	| SYN
	| 	| 00000372	| 01 55 55 05 05 88 00 5c **20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 ff ff 9a a0** eb 19 03	

### Struttura payload

Definizione del payload "Chiavi" — stessa struttura di [Utenti](#utenti) (26 byte per chiave, 32 chiavi + 4 byte di checksum), con il byte 0x00 che impacchetta due campi anziché uno. Per ogni chiave si ha:

Offset (relativo alla chiave)	| Significato	| Note
--------|---------------|-----
0x00	| Abilitazione (bit 0-1) + Specializzazione (bit 2-3)	| Abilitazione: bitmask `Credential.Enabling` sui due bit meno significativi. Specializzazione: `Key.Specialization` su `(byte & 0x0C) >> 2` — 0=nessuna, 1=cambio stato partizione, 2=controllo accessi, 3=controllo accessi limitato alle partizioni associate
0x01	| Partizioni associate	| Bitmask, LSB = partizione 1
0x02-0x19	| Nome	| 24 byte

### Esempio payload

Dati chiavi:

`00 01 # Ablitazione + specializzazione e settori associati`  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 # nome chiave (24 byte)`  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 `  
`00 01 `  
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20`  
`ff ff 9a a0 # Checksum blocco`  

## Parametri

Parametri della configurazione di sistema.

### Cattura stream

Porzione di stream relativo alla lettura dei parametri:

Offset TX	| Trasmissione	| Offset RX	| Ricezione	| Significato
----------------|---------------|---------------|---------------|------------
0000011A	| 01 55 55 00 00 00 00 26 ff 30 03	| 	| 	| PARAMETRI
	| 	| 0000006A	| 16	| SYN
	| 	| 00000079	| 01 55 55 00 00 1e 00 26 **00 00 00 00 00 01 01 01 01 01 00 00 00 00 05 00 11 03 55 55 55 55 0a 11 03 01 0f 00 ff ff fe 82** fa 16 03	

### Struttura payload

Definizione del payload "Parametri" (30 byte, offset 0-based), verificata direttamente su `serializer.ParametersEnablings`:

Offset	| Significato	| Note
--------|---------------|-----
0x00-0x04	| ?	| Non mappato da nessun campo del DTO
0x05, 0x07, 0x09	| Tempo burglar	| `Time`: 0=30s, 1=60s, 2=90s, 3=180s, 4=9min. **I tre offset contengono sempre lo stesso valore** (`data[5]=data[7]=data[9]`)
0x06	| Tempo pre-allarme	| `Time`, stessi valori
0x08	| Tempo emergenza	| `Time`, stessi valori
0x0a	| ?	| Non mappato da nessun campo del DTO
0x0b	| Mancanza rete	| `PowerLack`: 0=1h, 1=2h, 2=4h
0x0c	| ?	| Non mappato da nessun campo del DTO
0x0d	| Conteggio allarmi	| `AlarmCount`: 0=nessuno, 1=due, 2=quattro, 3=sei, 4=otto
0x0e	| Preavviso	| `Notice`: 0=nessuno, 5=5min, 10=10min, 15=15min, 20=20min
0x0f	| Programmatore orario	| `Enabling`: 0=disabilitato, 1=abilitato
0x10	| DST	| Bitmask: bit0=abilitato, bit1=ultima domenica (invece di prima)
0x11-0x14	| ?	| Non mappato da nessun campo del DTO
0x15	| Mese OFF DST	| `Month`: 1-12
0x16	| Mese ON DST	| `Month`: 1-12
0x17	| LAN	| `Enabling`: 0=disabilitato, 1=abilitato
0x18	| Play	| Bitmask: bit0=fault, bit1=settori, bit2=sistema, bit3=servizio
0x19	| Help	| Bit 7 (`0x80`)=abilitato, bit 0-2=indirizzo tastiera - 1
0x1a-0x1d	| Checksum blocco	|

### Esempio payload

Dati parametri:

`00 00 00 00 00 01 01 01 01 01 00 00 00 00 05 00` *`11`* `03 55 55 55 55 `  
`0a` *`11`* `03 # DST ottobre/marzo`  
`01 0f 00`  
`ff ff fe 82 # Checksum blocco`

Porzione di stream relativo alla scrittura dei parametri:

Offset TX	| Trasmissione	| Offset RX	| Ricezione	| Significato
----------------|---------------|---------------|---------------|------------
000002E8	| 01 55 55 00 00 1e 00 96 **00 00 00 00 00 02 11 01 02 11 01 02 00 00 00 00 05 00 11 03 55 55 55 55 0a 11 03 11 01 0f 00 ff ff fe 7f** f9 a6 03	| 	| 	| PARAMETRI
	| 	| 000000CB	| 16	| SYN

Dati parametri:

`00 00 00 00 00 02` *`11`* `01 02` *`11`* `01 02 00 00 00 00 05 00` *`11`* `03 55 55 55 55 0a` *`11`* `03` *`11`* `01 0f 00 `  
`ff ff fe 7f # Checksum blocco`

Porzione di stream relativo alla scrittura dei parametri:

Offset TX	| Trasmissione	| Offset RX	| Ricezione	| Significato
----------------|---------------|---------------|---------------|------------
000004B8	| 01 55 55 00 00 1e 00 96 **00 00 00 00 00 11 01 11 01 11 01 11 01 11 01 00 00 00 00 05 00 11 03 55 55 55 55 0a 11 03 11 01 0f 00 ff ff fe 82** f9 a6 03	| 	| 	| PARAMETRI
	| 	| 000000FE	| 16	| SYN

Dati parametri:

`00 00 00 00 00` *`11`* `01` *`11`* `01` *`11`* `01` *`11`* `01` *`11`* `01 00 00 00 00 05 00` *`11`* `03 55 55 55 55 0a` *`11`* `03` *`11`* `01 0f 00 `  
`ff ff fe 82 # Checksum blocco`

## Numeri telefonici

Dati dei numeri telefonici e dei relativi eventi che vengono trasmessi.

### Cattura stream

Porzione di stream relativo alla scrittura dei numeri telefonici:

Offset TX	| Trasmissione	| Offset RX	| Ricezione	| Significato
----------------|---------------|---------------|---------------|------------
000003B9	| 01 55 55 02 00 8c 00 e7 **ff ff ff ff ff ff ff ff ff ff ff ff ff ff f0 00 00 ff ff ff ff ff ff ff ff ff ff ff ff ff ff f0 00 00 ff ff ff ff ff ff ff ff ff ff ff ff ff ff f0 00 00 ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 00 00 ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 00 00 ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 00 00 ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 00 00 ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 00 00 ff ff ff ff** 87 85 03	| 	| 	| MODIFICA NUMERI TELEFONICI
	| 	| 000000B3	| 16	| SYN
00000450	| 01 55 55 02 11 01 8c 00 e7 **ff ff ff ff ff ff ff ff ff ff 00 00 00 ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 00 00 ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 00 00 ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 00 00 00 04 00 00 00 00 00 00 00 04 00 00 00 04 00 00 00 00 00 00 00 00 00 00 00 04 00 00 00 04 00 00 00 04 00 00 00 04 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 04 00 00 00 04 00 00 00 04 00 00 00 04 00 00 00 00 00 00** c9 e8 03			
	| 	| 000000B4	| 16	| SYN
000004E8	| 01 55 55 02 02 80 00 e7 **00 00 00 00 00 00 00 00 00 04 00 00 00 04 00 00 00 00 00 00 00 00 00 00 00 04 00 00 00 04 00 00 00 04 00 00 00 00 00 00 00 04 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 04 00 00 00 00 00 00 00 00 00 00 00 04 00 00 00 04 00 00 00 04 00 00 00 04 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 55 80** fa ec 03			
	| 	| 000000B5	| 16	| SYN

### Struttura payload

Definizione del payload "Phone numbers": sono riportati 12 numeri telefonici, ognuno dei quali presenta i seguenti dati:  
` `  

Offset (relativo al numero telefonico)	| Significato	| Note
----------------------------------------|---------------|-----
0x00-0x0d	| Numero telefonico	| Numero telefonico codificato in BCD (14 byte - 28 cifre)
0x0e	| Bitmask settori associati	| LSB = settore 1
0x0f	| Rete telefonica	| 00 = PSTN, 01 = GSM, 02 = LAN
0x10	| Modalità di invio	| 00 = Voce, 01 = IDP, 02 = ADF, 04 = Modem, 06 = SMS, 07 = C200b

**Numeri LAN/IP**: quando il campo "Rete telefonica" vale `0x02` (LAN), il numero di telefono viene sostituito da un indirizzo nel formato fisso `DDD.DDD.DDD.DDD:DDDDD` (ogni ottetto zero-paddato a 3 cifre, parte finale a 5 cifre). Codifica **confermata direttamente dal codice** — `serializer.PhoneNumber.serialize()` implementa esattamente questa logica: ogni cifra decimale in BCD, il punto `.` come nibble `0x0B`, i due punti `:` come nibble `0x0C`, con lo stesso commento originale dell'autore (`"In generale gli IP sono 001B002B003B004C00005"`) presente sia lì sia in `ClientConnection`. Il padding dell'ultimo nibble spaiato (per un numero dispari di cifre/separatori, come nell'esempio sotto) è `0x0F` — anch'esso nel codice (`bcdByte | 0x0F`).

Esempio verificato con una cattura reale, per l'indirizzo `192.168.001.100:00080`:

* sequenza cifre/separatori: `1 9 2 B 1 6 8 B 0 0 1 B 1 0 0 C 0 0 0 8 0`
* byte risultanti: `19 2b 16 8b 00 1b 10 0c 00 08 0f` (11 byte, l'ultimo nibble `f` di padding) — combacia esattamente con la cattura

Coerente con il `// FIXME: IP addresses in phone numbers!` ancora presente nel setter `PhoneNumber.setPhoneNumber()` del DTO — quel commento segnala solo che il DTO non valida/riconosce ancora esplicitamente il formato IP (accetta la stringa così com'è), non che la codifica sia incerta: la codifica stessa, lato serializer, è completa.

**Tabella di assegnazione eventi**: dopo i 12 record telefonici (204 byte) segue, negli offset assoluti restituiti da `PhoneNumber.Event.getOffset()`, una **word a 2 byte** per ciascun evento riportabile:

* La word è un **bitmask dei telefoni** assegnati a quell'evento (bit *i* = telefono *i+1*), confermato empiricamente: cattura con solo il telefono 1 abilitato su un evento → `0x0001`; stesso evento con telefono 1 **e** 2 → `0x0003`
* Gli offset **non sono consecutivi/ordinati** come nell'enum: sono sparsi nei restanti ~200 byte del payload (tra il termine dei record telefonici e il checksum), con ampie zone non utilizzate tra un evento e l'altro — coerente con le lunghe sequenze di `00 00 00 00...` osservate nei dump
* Il serializer inoltre **duplica** il valore di alcuni eventi su più offset contemporaneamente (mirror, come già visto per [C200B](#c200b)): `PNSCE_BURGLAR_ALARM` → anche `0x00e8`, `0x00ec`, `0x00f0`; `PNSCE_INPUT_INCLUSION_EXCLUSION` → anche `0x0148`; `PNSCE_TAMPERING` → anche `0x0104`, `0x0170`; `PNSCE_SYSTEM_FAULT` → anche `0x0130`; `PNSCE_PARTITIONS_SYSTEM_ON_OFF` → offset primario `0x0134` → anche `0x0138` e `0x0140` (non solo `0x0140` come riportato in una versione precedente di questo documento — bug di mirror scovato e corretto grazie alla suite di test round trip)

La tabella eventi è indicizzata dagli stessi 50 slot evento del payload [C200B](#c200b), vedi [Slot evento condivisi con i numeri telefonici](#slot-evento-condivisi-con-i-numeri-telefonici).

Layout completo del payload da 408 byte, verificato su `serializer.PhoneNumbersSendingCodes` (le righe marcate `?` non sono mappate da nessun campo del DTO):

Offset	| Significato	| Note
--------|---------------|-----
0x00-0xcb	| Numeri di telefono	| 12 record da 17 byte ciascuno, vedi sopra
0xcc-0xcd	| Tampering	| `Event.PNSCE_TAMPERING`; il serializer scrive lo stesso valore anche a `0x104-0x105` e `0x170-0x171` (mirror, non eventi distinti)
0xce-0xd3	| ?	| Non mappato da nessun campo del DTO
0xd4-0xd5	| Batteria scarica	| `Event.PNSCE_LOW_BATTERY`
0xd6-0xd7	| ?	|
0xd8-0xd9	| Mancanza rete	| `Event.PNSCE_MAINS_POWER`
0xda-0xe3	| ?	|
0xe4-0xe5	| Allarme intrusione	| `Event.PNSCE_BURGLAR_ALARM`; il serializer scrive lo stesso valore anche a `0xe8-0xe9`, `0xec-0xed`, `0xf0-0xf1` (mirror, non eventi distinti)
0xe6-0xe7	| ?	|
0xe8-0xe9	| (mirror di 0xe4-0xe5, allarme intrusione)	|
0xea-0xeb	| ?	|
0xec-0xed	| (mirror di 0xe4-0xe5, allarme intrusione)	|
0xee-0xef	| ?	|
0xf0-0xf1	| (mirror di 0xe4-0xe5, allarme intrusione)	|
0xf2-0xf3	| ?	|
0xf4-0xf5	| Pre-allarme	| `Event.PNSCE_PRE_ALARM`
0xf6-0x103	| ?	|
0x104-0x105	| (mirror di 0xcc-0xcd, tampering)	|
0x106-0x107	| ?	|
0x108-0x109	| Panico	| `Event.PNSCE_PANIC`
0x10a-0x10b	| ?	|
0x10c-0x10d	| Panico silenzioso	| `Event.PNSCE_SILENT_PANIC`
0x10e-0x10f	| ?	|
0x110-0x111	| Incendio	| `Event.PNSCE_FIRE_ALARM`
0x112-0x11f	| ?	|
0x120-0x121	| Emergenza medica	| `Event.PNSCE_MEDICAL_EMERGENCY`
0x122-0x123	| ?	|
0x124-0x125	| Guasto sistema	| `Event.PNSCE_SYSTEM_FAULT`; il serializer scrive lo stesso valore anche a `0x130-0x131` (mirror, non un evento distinto)
0x126-0x12f	| ?	|
0x130-0x131	| (mirror di 0x124-0x125, guasto sistema)	|
0x132-0x133	| ?	|
0x134-0x135	| Attivazione/disattivazione partizioni/sistema	| `Event.PNSCE_PARTITIONS_SYSTEM_ON_OFF`; il serializer scrive lo stesso valore anche a `0x138-0x139` e `0x140-0x141` (mirror, non eventi distinti)
0x136-0x137	| ?	|
0x138-0x139	| (mirror di 0x134-0x135, attivazione/disattivazione partizioni/sistema)	|
0x13a-0x13b	| ?	|
0x13c-0x13d	| Rapina	| `Event.PNSCE_HOLD_UP`
0x13e-0x13f	| ?	|
0x140-0x141	| (mirror di 0x134-0x135, attivazione/disattivazione partizioni/sistema)	|
0x142-0x143	| ?	|
0x144-0x145	| Esclusione/inclusione ingresso	| `Event.PNSCE_INPUT_INCLUSION_EXCLUSION`; il serializer scrive lo stesso valore anche a `0x148-0x149` (mirror, non un evento distinto)
0x146-0x147	| ?	|
0x148-0x149	| (mirror di 0x144-0x145, esclusione/inclusione ingresso)	|
0x14a-0x14f	| ?	|
0x150-0x151	| Manutenzione	| `Event.PNSCE_MAINTENANCE`
0x152-0x153	| ?	|
0x154-0x155	| Codice falso	| `Event.PNSCE_FALSE_CODE`
0x156-0x157	| ?	|
0x158-0x159	| Avviso generico	| `Event.PNSCE_NOTICES`
0x15a-0x163	| ?	|
0x164-0x165	| Allarme tecnico tipo 1	| `Event.PNSCE_TECHNOLOGICAL_ALARM_TYPE_1`
0x166-0x167	| ?	|
0x168-0x169	| Allarme tecnico tipo 2	| `Event.PNSCE_TECHNOLOGICAL_ALARM_TYPE_2`
0x16a-0x16b	| ?	|
0x16c-0x16d	| Allarme tecnico tipo 3	| `Event.PNSCE_TECHNOLOGICAL_ALARM_TYPE_3`
0x16e-0x16f	| ?	|
0x170-0x171	| (mirror di 0xcc-0xcd, tampering)	|
0x172-0x193	| ?	|
0x194-0x197	| Checksum blocco	|

### Esempio payload

Dati telefoni:

`20 1f ff ff ff ff ff ff ff ff ff ff ff ff # Numero telefonico codificato in BCD (14 byte — ElkrommFacade.PHONE_NUMBER_LENGTH = 28 cifre)`  
`ff # Maschera partizioni associate (bitmask, ElkrommUtils.packPartitions/unpackPartitions; qui vale 0xff = tutte le partizioni, motivo per cui inizialmente si confondeva col padding standard e sembrava parte del numero)`  
`00 # Rete telefonica (00 = PSTN, 01 = GSM, 02 = LAN)`  
`00 # Modalità di invio (00 = Voce, 01 = IDP, 02 = ADF, 04 = Modem, 06 = SMS, 07 = C200b)`  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff f0 `  
`00 00 `  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff f0 `  
`00 00 `  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 `  
`00 00 `  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 `  
`00 00 `  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 `  
`00 00 `  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 `  
`00 00 `  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 `  
`00 00 `  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 `  
`00 00 `  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 `  
`00 00 `  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 `  
`00 00 `  
`ff ff ff ff ff ff ff ff ff ff ff ff ff ff 00 `  
`00 00 `  
`00` *`11`* `01 00 00 # Flag attivazione eventi per i 12 numeri telefonici (2 byte, LSB = telefono 1) + 2 byte ignoti (Hp: protocollo C200b)`  
`00 00 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00` *`11`* `01 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00` *`11`* `01 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00` *`11`* `01 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`00 00 00 00 `  
`ff ff 57 75 # Checksum blocco`

## Parametri telefonici

Parametri del compositore telefonico.

### Struttura payload

Definizione del payload "Parametri telefonici" (20 byte, offset 0-based), verificata su `serializer.PhoneParameters`:

Offset	| Significato	| Note
--------|---------------|-----
0x00-0x04	| ?	| Non mappato da nessun campo del DTO
0x05	| Ritardo chiamata	| `Enabling`: 0=disabilitato, 1=abilitato
0x06	| ?	| Non mappato da nessun campo del DTO
0x07	| Richiamata	| `ReturnCall`: 0=disabilitato, 1=tipo A, 2=tipo B
0x08	| Telesorveglianza	| `Enabling`
0x09	| Modalità invio messaggi vocali	| `VoiceMessagesSendingMode`: 0=nessuno, 1-4=modalità 1-4
0x0a	| ?	| Non mappato da nessun campo del DTO
0x0b	| Frequenza chiamata di test ciclica	| `CyclicTestCallFrequency`: 0=disabilitato, 1=24h, 2=a sistema inserito
0x0c	| Indice numero telefonico per la chiamata di test	| 0-12 (0 se disabilitato)
0x0d	| Ora chiamata di test	| 0-23
0x0e	| Minuto chiamata di test	| 0-59
0x0f	| Intervallo chiamata di test	| `CyclicTestCallInterval`: 0=1h, 1=4h, 2=8h, 3=12h, 4=24h, 5=48h, 6=72h, 7=96h, 8=120h, 9=144h, 10=168h
0x10-0x13	| Checksum blocco	|

**Nota**: mappatura offset→campo verificata direttamente sul serializer; il comando `0xe6` non è mai stato collegato in tabella a una lettura `0x56 PHONE PARAMETERS` corrispondente — verificare se condividono lo stesso formato dati, come avviene per `0x26`/`0x96`.

## PSTN GSM

Parametri delle reti telefoniche tradizionale (PSTN) e cellulare (GSM), ove installata la scheda GSM.

### Struttura payload

Definizione del payload "PSTN GSM" (21 byte, offset 0-based), verificata su `serializer.PSTNGSM`:

Offset	| Significato	| Note
--------|---------------|-----
0x00	| Abilita rete PSTN	| `Enabling`
0x01	| Paese	| `Country`: 0=Italia, 1=Francia, 2=Germania, 3=Rep. Ceca, 4=Polonia, 5=Spagna, 6=Portogallo, 7=Grecia, 8=Inghilterra
0x02-0x03	| ?	| Non mappato da nessun campo del DTO
0x04	| Cifra accesso PABX locale	| `PABXLocalAccessDigit`: 0-9, `0xff`=disabilitato
0x05	| Controllo tono	| `Enabling`
0x06	| Controllo risposta	| `Enabling`
0x07	| Test linea PSTN	| `PSTNLineTestFrequency`: 0=disabilitato, 1=24h, 2=a sistema inserito
0x08	| Squilli segreteria PSTN	| `PSTNAnsweringMachineRings`: 0=disabilitato, 2/4/8=numero di squilli
0x09	| Abilita rete GSM	| `Enabling`
0x0a	| Segreteria GSM (nessuno squillo)	| `Enabling`
0x0b	| SMS in ingresso	| `Enabling`
0x0c-0x0e	| PIN GSM	| BCD, 3 byte; `0xff 0xff 0xff` = nessun PIN impostato
0x0f	| Mese di scadenza	|
0x10	| Anno di scadenza	|
0x11-0x14	| Checksum blocco	|

## SMS

Comando `0x59 SMS` (lettura bulk di tutti i messaggi, vedi [Tipologie di comando](#tipologie-di-comando))

### Struttura payload

Payload 364 byte, un blocco di 40 caratteri per messaggio (padding `0xff`), **nello stesso ordine** dell'enum `SMSs.SMSIndex`.

Offset	| Significato	| Note
--------|---------------|-----
0x00-0x27	| Messaggio 1	| `SMS_BURGLAR` (intrusione), ASCII, padding `0xff`
0x28-0x4f	| Messaggio 2	| `SMS_TECHNICAL_ALARM_1`
0x50-0x77	| Messaggio 3	| `SMS_TECHNICAL_ALARM_2`
0x78-0x9f	| Messaggio 4	| `SMS_TECHNICAL_ALARM_3`
0xa0-0xc7	| Messaggio 5	| `SMS_FIRE` (incendio)
0xc8-0xef	| Messaggio 6	| `SMS_PARTITION_ON` (partizione attivata)
0xf0-0x117	| Messaggio 7	| `SMS_PARTITION_OFF` (partizione disattivata)
0x118-0x13f	| Messaggio 8	| `SMS_TAMPERING` (manomissione)
0x140-0x167	| Messaggio 9	| `SMS_NOTICE` (nota)
0x168-0x16b	| Checksum blocco	|

Comando `0xa0 SMS PROGRAMMING` (scrittura singola istanza, confermata raggiungibile via `ElkrommFacadeImpl.setSMS()`, vedi [Tipologie di comando](#tipologie-di-comando)): payload 41 byte, verificato su `serializer.SingleSMS`.

Offset	| Significato	| Note
--------|---------------|-----
0x00	| Indice	| **1-based** (`SMSIndex.ordinal() + 1`): 1=burglar, 2-4=tech.alarm 1-3, 5=fire, 6=partition on, 7=partition off, 8=tampering, 9=notice
0x01-0x28	| Messaggio	| 40 byte ASCII, padding `0xff`

### Esempio payload

Dump catturato:

```
0000: 01 41 67 61 69 6e 3f ff  ff ff ff ff ff ff ff ff
0010: ff ff ff ff ff ff ff ff  ff ff ff ff ff ff ff ff
0020: ff ff ff ff ff ff ff ff  ff
```

Il testo `41 67 61 69 6e 3f` decodifica in ASCII come **"Again?"** — testo di prova inserito dall'autore in Hi-Connect. Indice `0x01` = `SMS_BURGLAR`.

## C200B

Comando: `0xe8 SET C200B` (scrittura, mai letta/collegata a `0x58 C200B` in tabella comandi).

### Struttura payload

Payload 168 byte, verificato su `serializer.C200bParameters`.

Offset	| Significato	| Note
--------|---------------|-----
0x00-0x31	| Blocco opaco	| 50 byte, conservati così come sono, vedi [Blocco opaco](#blocco-opaco-0x00-0x31)
0x32	| Tampering	| `Event.C2PE_TAMPERING`; il serializer scrive lo stesso valore anche a `0x40` e `0x5b` (mirror, non eventi distinti)
0x33	| ?	|
0x34	| Batteria scarica	| `Event.C2PE_LOW_BATTERY`
0x35	| Mancanza rete	| `Event.C2PE_MAINS_POWER`
0x36-0x37	| ?	|
0x38	| Allarme intrusione	| `Event.C2PE_BURGLAR_ALARM`; mirror anche a `0x39`, `0x3a`, `0x3b`
0x39-0x3b	| (mirror di 0x38)	|
0x3c	| Pre-allarme	| `Event.C2PE_PRE_ALARM`
0x3d-0x3f	| ?	|
0x40	| (mirror di 0x32, tampering)	|
0x41	| Panico	| `Event.C2PE_PANIC`
0x42	| Panico silenzioso	| `Event.C2PE_SILENT_PANIC`
0x43	| Incendio	| `Event.C2PE_FIRE_ALARM`
0x44-0x46	| ?	|
0x47	| Emergenza medica	| `Event.C2PE_MEDICAL_EMERGENCY`
0x48	| Guasto sistema	| `Event.C2PE_SYSTEM_FAULT`; mirror anche a `0x4b`
0x49	| ?	|
0x4a	| Attivazione/disattivazione partizioni	| `Event.C2PE_PARTITIONS_ON_OFF`
0x4b	| (mirror di 0x48, guasto sistema)	|
0x4c	| Attivazione/disattivazione sistema	| `Event.C2PE_SYSTEM_ON_OFF`; mirror anche a `0x4d`, `0x4f`
0x4d	| (mirror di 0x4c)	|
0x4e	| Rapina	| `Event.C2PE_HOLD_UP`
0x4f	| (mirror di 0x4c)	|
0x50	| Esclusione/inclusione ingresso	| `Event.C2PE_INPUT_INCLUSION_EXCLUSION`; mirror anche a `0x51`
0x51	| (mirror di 0x50)	|
0x52	| Chiamata di test ciclica	| `Event.C2PE_CYCLICAL_TEST_CALL`
0x53	| Manutenzione	| `Event.C2PE_MAINTENANCE`
0x54	| Codice falso	| `Event.C2PE_FALSE_CODE`
0x55-0x57	| ?	|
0x58	| Allarme tecnico tipo 1	| `Event.C2PE_TECHNOLOGICAL_ALARM_TYPE_1`
0x59	| Allarme tecnico tipo 2	| `Event.C2PE_TECHNOLOGICAL_ALARM_TYPE_2`
0x5a	| Allarme tecnico tipo 3	| `Event.C2PE_TECHNOLOGICAL_ALARM_TYPE_3`
0x5b	| (mirror di 0x32, tampering)	|
0x5c-0x63	| ?	|
0x64-0xa3	| Codici ingresso	| 64 byte, uno per ingresso logico (`MAX_LOGICAL_INPUTS`), `0xff` se l'ingresso non esiste
0xa4-0xa7	| Checksum blocco	|

### Blocco opaco (0x00-0x31)

I primi 50 byte del payload **non sono interpretati** dalla libreria: `dto.C200bParameters` li conserva così come sono (`getReserved()` / `setReserved()`), il serializer li riscrive invariati e il checksum del blocco li include. Arrivano dalla centrale: Hi-Connect li memorizza quando legge il blocco e li rimanda invariati quando lo scrive (`0xe8`), quindi un client che voglia riscrivere la configurazione letta deve preservarli (un serializer che li azzera produce un payload diverso e un checksum diverso).

Layout osservato su una centrale reale (versione del firmware V03.01) e riportato nell'ultima colonna della tabella seguente: un byte per **slot evento**, con il numero dello slot uguale all'offset del byte, e `0xfe` per gli slot senza evento. I valori formano sequenze di numeri consecutivi per famiglia di evento (`0x15-0x18` per i quattro slot dell'intrusione, `0x3d-0x40` per attivazione/disattivazione sistema, rapina e relativo mirror), e gli slot dell'intrusione e quelli del tampering hanno tutti valori *distinti*, quindi sembrano classi di evento distinte del firmware e non copie. Il significato effettivo dei valori **non è confermato**: una lettura possibile è che identifichino le classi di evento, forse i tipi di evento del registro della centrale.

### Slot evento condivisi con i numeri telefonici

Il payload C200B e la tabella eventi dei [Numeri telefonici](#numeri-telefonici) sono indicizzati dagli stessi 50 **slot evento** (verificato su `serializer.C200bParameters` e `serializer.PhoneNumbersSendingCodes`):

* C200B: lo slot *i* ha il suo codice di 1 byte all'offset `0x32 + i` e, nel blocco opaco, il suo identificatore all'offset `i`;
* Numeri telefonici: lo slot *i* ha la sua bitmask dei telefoni all'offset `0xcc + 4*i` (una word di 2 byte, seguita da 2 byte non mappati da nessun campo del DTO);
* i mirror sono gli stessi nei due blocchi (gli slot 7-9 sono mirror dello slot 6, gli slot 14 e 41 dello slot 0, lo slot 25 dello slot 22, gli slot 27 e 29 dello slot 26, lo slot 31 dello slot 30).

Non tutti gli eventi sono disponibili su ogni protocollo o canale: l'avviso generico (slot 35), per esempio, esiste solo per voce e SMS (è legato alla scadenza della SIM), quindi ha un identificatore ma non un codice C200B. Lo slot 24 (attivazione/disattivazione partizioni) e lo slot 32 (chiamata di test ciclica) sono mappati solo da C200B. Un `?` accanto a un offset indica che nessun campo del DTO lo mappa.

Slot	| Offset C200B	| Offset numeri telefonici	| Evento	| Id osservato
-----|-----|-----|-----|-----
0	| 0x32	| 0xcc	| Tampering	| 0x00
1	| 0x33 ?	| 0xd0 ?	| ?	| 0xfe
2	| 0x34	| 0xd4	| Batteria scarica	| 0x02
3	| 0x35	| 0xd8	| Mancanza rete	| 0x03
4	| 0x36 ?	| 0xdc ?	| ?	| 0xfe
5	| 0x37 ?	| 0xe0 ?	| ?	| 0xfe
6	| 0x38	| 0xe4	| Allarme intrusione	| 0x15
7	| 0x39	| 0xe8	| (mirror dello slot 6)	| 0x16
8	| 0x3a	| 0xec	| (mirror dello slot 6)	| 0x17
9	| 0x3b	| 0xf0	| (mirror dello slot 6)	| 0x18
10	| 0x3c	| 0xf4	| Pre-allarme	| 0x19
11	| 0x3d ?	| 0xf8 ?	| ?	| 0xfe
12	| 0x3e ?	| 0xfc ?	| ?	| 0xfe
13	| 0x3f ?	| 0x100 ?	| ?	| 0xfe
14	| 0x40	| 0x104	| (mirror dello slot 0)	| 0x1d
15	| 0x41	| 0x108	| Panico	| 0x1e
16	| 0x42	| 0x10c	| Panico silenzioso	| 0x1f
17	| 0x43	| 0x110	| Incendio	| 0x20
18	| 0x44 ?	| 0x114 ?	| ?	| 0xfe
19	| 0x45 ?	| 0x118 ?	| ?	| 0x25
20	| 0x46 ?	| 0x11c ?	| ?	| 0x26
21	| 0x47	| 0x120	| Emergenza medica	| 0x24
22	| 0x48	| 0x124	| Guasto sistema	| 0x27
23	| 0x49 ?	| 0x128 ?	| ?	| 0x44
24	| 0x4a	| 0x12c ?	| Attivazione/disattivazione partizioni (solo C200B)	| 0x31
25	| 0x4b	| 0x130	| (mirror dello slot 22)	| 0x37
26	| 0x4c	| 0x134	| Attivazione/disattivazione sistema	| 0x3d
27	| 0x4d	| 0x138	| (mirror dello slot 26)	| 0x3e
28	| 0x4e	| 0x13c	| Rapina	| 0x3f
29	| 0x4f	| 0x140	| (mirror dello slot 26)	| 0x40
30	| 0x50	| 0x144	| Esclusione/inclusione ingresso	| 0x45
31	| 0x51	| 0x148	| (mirror dello slot 30)	| 0x46
32	| 0x52	| 0x14c ?	| Chiamata di test ciclica (solo C200B)	| 0x4d
33	| 0x53	| 0x150	| Manutenzione	| 0x4f
34	| 0x54	| 0x154	| Codice falso	| 0x55
35	| 0x55 ?	| 0x158	| Avviso generico (solo numeri telefonici)	| 0x58
36	| 0x56 ?	| 0x15c ?	| ?	| 0xfe
37	| 0x57 ?	| 0x160 ?	| ?	| 0xfe
38	| 0x58	| 0x164	| Allarme tecnico tipo 1	| 0x2b
39	| 0x59	| 0x168	| Allarme tecnico tipo 2	| 0x2c
40	| 0x5a	| 0x16c	| Allarme tecnico tipo 3	| 0x2d
41	| 0x5b	| 0x170	| (mirror dello slot 0)	| 0x06
42	| 0x5c ?	| 0x174 ?	| ?	| 0xfe
43	| 0x5d ?	| 0x178 ?	| ?	| 0xfe
44	| 0x5e ?	| 0x17c ?	| ?	| 0xfe
45	| 0x5f ?	| 0x180 ?	| ?	| 0xfe
46	| 0x60 ?	| 0x184 ?	| ?	| 0x80
47	| 0x61 ?	| 0x188 ?	| ?	| 0xfe
48	| 0x62 ?	| 0x18c ?	| ?	| 0xfe
49	| 0x63 ?	| 0x190 ?	| ?	| 0xfe

## Time programmer e Day class commands

Comandi coinvolti: `0xe4 SET TIME PROGRAMMER` (scrittura, blocco intero) e `0xa1 DAY CLASS CMDS` (scrittura singola istanza, confermata raggiungibile via `ElkrommFacadeImpl.setDayClassCommands()`). L'"istanza" per `DAY_CLASS_CMDS` è la classe giorno stessa, enum `DayClassCommands.DayClass`: `DCCDC_WORKING_DAY` (`0x00`), `DCCDC_PRE_HOLIDAY` (`0x01`), `DCCDC_HOLIDAY` (`0x02`).

### Struttura payload

Definizione del payload "SET TIME PROGRAMMER" (131 byte), verificata su `serializer.TimeProgrammer`:

Offset	| Significato	| Note
--------|---------------|-----
0x00-0x27	| Comandi giorno lavorativo	| 8 comandi × 5 byte, vedi tabella "Comando" sotto
0x28-0x4f	| Comandi pre-festivo	| 8 comandi × 5 byte
0x50-0x77	| Comandi festivo	| 8 comandi × 5 byte
0x78	| Classe giorno — lunedì	| `DayClass`: 0=lavorativo, 1=pre-festivo, 2=festivo
0x79	| Classe giorno — martedì	|
0x7a	| Classe giorno — mercoledì	|
0x7b	| Classe giorno — giovedì	|
0x7c	| Classe giorno — venerdì	|
0x7d	| Classe giorno — sabato	|
0x7e	| Classe giorno — domenica	|
0x7f-0x82	| Checksum blocco	|

Definizione del payload "DAY CLASS CMDS" (41 byte, scrittura singola istanza — nessun checksum di blocco, coerente con le altre scritture di singola istanza), verificata su `serializer.DayClassCommands`:

Offset	| Significato	| Note
--------|---------------|-----
0x00	| Classe giorno	| `DayClass`, identifica quale dei tre set di comandi si sta scrivendo
0x01-0x28	| 8 comandi	| 5 byte ciascuno, vedi tabella "Comando" sotto

**Comando** (`Command` DTO, 5 byte, usato sia dentro `SET_TIME_PROGRAMMER` sia in `DAY_CLASS_CMDS`; se `Action` vale `CA_NONE` i byte 0x01-0x04 non vengono scritti dal serializer):

Offset (relativo al comando)	| Significato	| Note
--------|---------------|-----
0x00	| Azione	| `Command.Action`: 0=nessuna, 1=abilita, 2=disabilita
0x01	| Oggetto	| Indice dell'oggetto (settore o utente, in base al byte successivo)
0x02	| Tipo oggetto	| `Command.ObjectType`: `0x10`=settori, `0x40`=utente — commento nel codice segnala "more to come: keys, outputs", quindi la lista potrebbe non essere completa
0x03	| Ora	|
0x04	| Minuto	|

Esempio dal dump `WORKING_DAY_CMD`: comando 1 → ora 1, minuto 2, enable, user 13 (dedotto dal commento originale, non riverificato byte-per-byte contro l'esadecimale).

## Input

Struttura condivisa (38 byte), usata all'interno di ogni espansione (fino a 8 per espansione, [Blocco B](#blocco-b)) e per i due ingressi di bordo di ciascun [Keypad](#keypads)/[Reader](#readers). Uno slot con `logicNumber` (offset 0x00) a `0x00` è considerato non usato — **la centrale non azzera in modo affidabile gli altri campi in questo caso**: `Specialization` in particolare può contenere il valore residuo dell'ultima configurazione reale che quell'ingresso ha avuto (verificato: un ingresso riconfigurato da `DELAYED` a `NOT_USED` continua a riportare `DELAYED`, per poi cambiare in `IMMEDIATE` dopo un uso successivo dell'ingresso per altri test). Per questo motivo `serializer.Input` **deserializza sempre** un oggetto (anche per slot non usati), invece di restituire `null` come in una versione precedente del codice — è l'unico modo per rispettare il round trip, dato che il contenuto non è standardizzabile a un default fisso. Il comportamento non si presenta su [Output](#output), sempre azzerato in modo affidabile dalla centrale quando non usato.

### Struttura payload

Offset	| Significato	| Note
--------|---------------|-----
0x00	| Numero logico dell'ingresso	| `0x00` = slot non usato (vedi nota sopra sul contenuto residuo)
0x01	| Configurazione	| `Configuration`: 0=non usato, 1=NC, 2=NA, 3=NC bilanciato singolo, 4=NC doppio bilanciato, 7=shock, 8=roller
0x02	| Specializzazione	| `Specialization`: vedi enum, 20 valori (immediato, ritardato, primo ingresso, incendio, tamper, ...)
0x03	| Sensibilità (bit alti) + Flags (bit bassi) + bit di esclusione live	| Sensibilità: `0x80`=bassa, `0x40`=media, `0x00`=alta (solo per shock/roller). Flags (bitmask): `0x01`=esclusione abilitata, `0x02`=doppio rilascio, `0x08`=OR settori. **Il bit `0x10` non è gestito da nessun campo statico**: la centrale lo alza quando l'ingresso è **attualmente escluso** (stato live, non configurazione — coincide esattamente con `ElkrommFacade.InputStatus.IS_EXCLUDED`) e lo riabbassa quando l'ingresso viene reincluso. Confermato su hardware reale in tre contesti indipendenti: espansioni, tastiere (sia sui propri ingressi di bordo), e per analogia (non verificato) sui reader. Il bit va sempre escluso dal calcolo del checksum di blocco (vedi [Blocco B](#blocco-b)); Hi-Connect lo scrive sempre a zero
0x04	| Telecamera associata	| `Video`: 0=nessuna, poi bitmask 0x10/0x20/0x40/0x80 per le camere 1-4
0x05	| Partizioni associate	| Bitmask, LSB = partizione 1
0x06-0x1d	| Nome	| 24 byte
0x1e-0x21	| ?	| Non mappato da nessun campo del DTO
0x22	| Ritardo	| `Delay`: 0=5s, 1=10s, 2=30s, 3=60s, 4=90s, 5=5min, 6=20s
0x23-0x25	| ?	| Non mappato da nessun campo del DTO

## Output

Struttura condivisa (37 byte), usata all'interno di ogni espansione (fino a 6 per espansione, [Blocco B](#blocco-b)). Come per [Input](#input), uno slot con `logicNumber` (offset 0x00) a `0x00` è considerato non usato.

### Struttura payload

Offset	| Significato	| Note
--------|---------------|-----
0x00	| Numero logico dell'uscita	| `0x00` = slot non usato
0x01	| Tipo	| `Type`: 0=non usata, 1=normalmente bassa, 2=normalmente alta
0x02	| Partizioni associate	| Bitmask, LSB = partizione 1
0x03	| Specializzazione	| `Specialization`: 31 valori (burglar, pre-alarm, tamper, gong, buzzer, stato partizioni, ...)
0x04-0x07	| ?	| Non mappato da nessun campo del DTO
0x08-0x1f	| Nome	| 24 byte
0x20-0x24	| ?	| Non mappato da nessun campo del DTO

## Blocco B

Dati delle espansioni.

### Cattura stream

Porzione di stream relativo alla lettura del blocco B:

Offset TX	| Trasmissione	| Offset RX	| Ricezione	| Significato
----------------|---------------|---------------|---------------|------------
000001EB	| 01 55 55 00 00 00 00 51 ff 05 03	| 	| 	| BLOCCO B
	| 	| 0000007D	| 16	| SYN
	| 	| 0000007E	| 01 55 55 0c 00 8c 00 51 **00 00 00 30 33 30 31 01 04 11 03 09 00 01 56 4f 4c 20 5a 4f 4e 41 20 47 49 4f 52 4e 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 02 ff ff 00 02 04 00 09 00 01 56 4f 4c 20 43 41 4d 45 52 49 4e 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 11 03 04 00 09 00 01 56 4f 4c 20 53 54 55 44 49 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 04 04 00 09 00 01 56 4f 4c 20 42 41 47 4e 4f 00 00 00 00** ea 7f 03	
000001F6	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000117	| 16	| SYN
	| 	| 00000118	| 01 55 55 0c 01 8c 00 51 **00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 05 04 00 19 00 01 56 4f 4c 20 43 41 4d 45 52 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 06 04 05 09 00 0d 50 4f 52 54 4f 4e 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 07 04 00 09 00 08 50 45 52 53 49 41 4e 41 20 5a 4f 4e 41 20 47 49 4f 52 4e 4f 00 00 00 00 00 00 00 00 00 ff ff 00 08 04 00 09 00 04 46** eb 37 03	
00000201	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 000001AF	| 16	| SYN
	| 	| 000001B0	| 01 55 55 0c 02 8c 00 51 **49 4e 45 53 54 52 41 20 5a 4f 4e 41 20 47 49 4f 52 4e 4f 00 00 00 00 00 00 00 00 00 ff ff 00 01 02 ff 1d 00 00 00 00 53 49 52 45 4e 41 20 45 53 54 45 52 4e 41 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 02 02 ff 1d 00 00 00 00 53 49 52 45 4e 41 20 49 4e 54 45 52 4e 41 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 11 03 02 ff 14 00 00 00 00 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00** e6 29 03	
0000020C	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000248	| 16	| SYN
	| 	| 00000249	| 01 55 55 0c 11 03 8c 00 51 **00 00 04 02 f1 15 00 00 00 00 43 41 53 41 20 53 45 54 54 4f 52 45 20 41 54 54 49 56 4f 00 00 00 00 00 00 00 00 00 00 05 02 ff 0e 00 00 00 00 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 06 02 ff 01 00 00 00 00 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 55 43 20 20 20 20 20 20 20 20 00 00 00 00 00 00 00 00 00 00 00 00 00 00 c9 20 00** ed 18 03	
00000217	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 000002E1	| 16	| SYN
	| 	| 000002E2	| 01 55 55 0c 04 8c 00 51 **01 00 30 32 30 30 09 04 00 09 00 08 50 45 52 53 49 41 4e 41 20 43 41 4d 45 52 49 4e 41 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 0a 04 00 09 00 04 46 49 4e 45 53 54 52 41 20 43 41 4d 45 52 49 4e 41 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 0b 04 00 09 00 08 50 45 52 53 49 41 4e 41 20 53 54 55 44 49 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 0c 04 00 09 00 04 46 49 4e 45 53 54 52 41 20 53 54 55 44 49** e5 77 03	
00000222	| 01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000379	| 16	| SYN
	| 	| 0000037A	| 01 55 55 0c 05 8c 00 51 **4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 0d 04 00 09 00 08 50 45 52 53 49 41 4e 41 20 42 41 47 4e 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 0e 04 00 09 00 04 46 49 4e 45 53 54 52 41 20 42 41 47 4e 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 0f 04 00 09 00 08 50 45 52 53 49 41 4e 41 20 43 41 4d 45 52 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 10 04 00 09 00 04 46 49** e9 33 03	
0000022D	01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000411	| 16	| SYN
	| 	| 00000412	| 01 55 55 0c 06 8c 00 51 **4e 45 53 54 52 41 20 43 41 4d 45 52 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 07 02 ff 00 00 00 00 00 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 08 02 ff 11 03 00 00 00 00 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 09 02 ff 14 00 00 00 00 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00** ec 23 03	
00000238	01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 000004AA	| 16	| SYN
	| 	| 000004AB	| 01 55 55 0c 07 8c 00 51 **00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 45 50 20 30 31 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 21 20 00 02** fa ad 03	
00000243	01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000542	| 16	| SYN
	| 	| 00000543	| 01 55 55 0c 08 8c 00 51 **00 30 32 30 30 11 11 04 00 09 00 02 50 4f 52 54 41 20 47 41 52 41 47 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 12 04 11 03 09 00 02 56 4f 4c 20 47 41 52 41 47 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 13 04 00 09 00 02 42 41 53 43 55 4c 41 4e 54 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 14 04 05 09 00 02 50 45 44 4f 4e 41 4c 45 00 00 00 00 00 00 00** eb ec 03	
0000024E	01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 000005DC	| 16	| SYN
	| 	| 000005DD	| 01 55 55 0c 09 8c 00 51 **00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 15 04 00 09 00 02 53 4f 54 54 4f 53 43 41 4c 41 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 16 02 07 09 00 ff 50 4f 4d 50 45 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 00 00 00 09 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 00 00 00 09 00 01 2e 2e 2e** e8 bb 03	
00000259	01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 00000674	| 16	| SYN
	| 	| 00000675	| 01 55 55 0c 0a 8c 00 51 **20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 0a 01 f2 14 00 00 00 00 47 41 52 41 47 45 20 53 45 54 54 4f 52 45 20 41 54 54 49 56 4f 00 00 00 00 00 00 00 00 0b 02 ff 11 03 00 00 00 00 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 0c 02 ff 14 00 00 00 00 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00** ea 4c 03	
00000264	01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 0000070D	| 16	| SYN
	| 	| 0000070E	| 01 55 55 0c 0b 8c 00 51 **00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 45 50 20 30 32 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 f2 16 ff ff 2c** f7 b9 03	
0000026F	01 55 55 00 00 00 00 65 fe f1 03	| 	| 	| SEND
	| 	| 000007A5	| 16	| SYN
	| 	| 000007A6	| 01 55 55 0c 0c 01 00 51 **af** fe 3d 03	

### Struttura payload

Ogni espansione occupa un blocco fisso di 559 byte (`EXPANSION_SIZE`), ripetuto per il numero di espansioni presenti (0-7); il blocco complessivo termina con i consueti 4 byte di checksum.

Offset (relativo all'espansione)	| Significato	| Note
--------|---------------|-----
0x00	| ?	| Non mappato da nessun campo del DTO
0x01	| Indirizzo bus	| `0x00` = unità centrale, `0x01` = prima espansione etc
0x02	| ?	| Non mappato da nessun campo del DTO
0x03-0x06	| Versione firmware	| stringa ASCII, es. `"0301"`
0x07-0x136	| 8 ingressi	| 38 byte ciascuno, vedi [Input](#input)
0x137-0x214	| 6 uscite	| 37 byte ciascuna, vedi [Output](#output). **ATTENZIONE:** le espansioni hanno 3 output, solo quella inglobata nell'unità centrale (indirizzo 0x00) ne ha 6
0x215-0x22c	| Nome	| 24 byte
0x22d-0x22e	| ?	| **Non fornito dal client in scrittura** (Hi-Connect invia sempre `0x00 0x00` su `EXPANSION PROGRAMMING`/0x91), valorizzato dalla centrale in lettura con contenuto non ancora identificato — va escluso dal calcolo del checksum di blocco (vedi nota sotto)
0x22f	| Seconda espansione	| Si ripetono i campi precedenti
...	|
x-3,x	| Checksum	| Gli ultimi 4 byte sono il checksum di blocco

**Nota sul checksum**: su una centrale MP-508 v03.01 reale, il checksum di blocco calcolato secondo l'algoritmo standard (vedi [Tipologie di comando](#tipologie-di-comando)) non combacia con quello incorporato dalla centrale, a meno di azzerare preventivamente, per ciascuna espansione: i 2 byte a offset relativo 0x22d-0x22e sopra descritti, **e** il bit `0x10` di *ogni* ingresso (offset relativo `7 + i*38 + 3` per l'ingresso i-esimo) — vedi [Input](#input). Il codice attuale (`serializer.Expansions`) applica questa doppia correzione prima di verificare il checksum, e lancia eccezione se ancora non combacia.

**Lo stesso identico fenomeno è stato confermato su hardware reale anche su [Keypads](#keypads)** (con l'unica differenza che lì basta un solo byte anziché due — vedi sezione dedicata), rafforzando l'idea che sia un pattern architetturale della centrale (stato dinamico "infilato" in byte altrimenti di configurazione statica), non una particolarità delle sole espansioni. La stessa correzione (2 byte di coda + bit `0x10` sui due ingressi di bordo) è stata applicata **per analogia, "sulla fiducia"**, anche a [Readers](#readers) — non verificabile sull'hardware dell'autore, che non possiede reader fisici. Per questo motivo, solo su Readers il controllo del checksum resta un `logger.warn()` invece di un'eccezione: se l'ipotesi si rivelasse sbagliata su qualche installazione reale, il sintomo sarebbe un warning nei log, non un errore bloccante. Il byte "misterioso" di [Settori](#settori) (offset 0x148) potrebbe essere della stessa famiglia, ma lì non c'è granularità per-ingresso, quindi il collegamento resta un'ipotesi debole, non verificata.

Resta invece del tutto irrisolto **cosa siano realmente** i 2 byte a offset 0x22d-0x22e di ogni espansione (commento nel codice: `// FIXME: single expansion checksum???`) — sappiamo solo che vanno esclusi dal calcolo, non cosa contengano. Non è chiaro se il comportamento generale sia specifico del firmware v03.01 o valga su altre versioni/modelli.

### Esempio payload

Dati blocco B:

`00 00 00`   
`30 33 30 31 # 0301 versione centrale`  
`01 04` *`11`* `03 09 00 01 # Ingresso centrale: numero logico, configurazione (4 = NC Double Bal, 2 = NO), specializzazione (3 = way, 0 = immediate, 5 = first/last entry, 7 = tecno type 1), escludibile etc?, aux?, settori`  
`56 4f 4c 20 5a 4f 4e 41 20 47 49 4f 52 4e 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 02 ff ff 00 `  
`02 04 00 09 00 01`   
`56 4f 4c 20 43 41 4d 45 52 49 4e 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
*`11`* `03 04 00 09 00 01`   
`56 4f 4c 20 53 54 55 44 49 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`04 04 00 09 00 01`   
`56 4f 4c 20 42 41 47 4e 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`05 04 00 19 00 01`   
`56 4f 4c 20 43 41 4d 45 52 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`06 04 05 09 00 0d`   
`50 4f 52 54 4f 4e 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`07 04 00 09 00 08`   
`50 45 52 53 49 41 4e 41 20 5a 4f 4e 41 20 47 49 4f 52 4e 4f 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`08 04 00 09 00 04`   
`46 49 4e 45 53 54 52 41 20 5a 4f 4e 41 20 47 49 4f 52 4e 4f 00 00 00 00 00 00 00 00 00 ff ff 00`   
`01 02 ff 1d 00 00 00 00 # Uscita centrale: numero logico, tipo uscita (1 = NL, 2 = NH), settori, specializzazione (1d = burglar/tamper, 14 = and TC, 15 = or TC, 0e = tel fault, 01 = pre alarm, 00 = burglar, 03 = tampering), ?, ?,`   `?, ?`  
`53 49 52 45 4e 41 20 45 53 54 45 52 4e 41 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 `  
`02 02 ff 1d 00 00 00 00`   
`53 49 52 45 4e 41 20 49 4e 54 45 52 4e 41 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 `  
*`11`* `03 02 ff 14 00 00 00 00`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 `  
`04 02 f1 15 00 00 00 00`   
`43 41 53 41 20 53 45 54 54 4f 52 45 20 41 54 54 49 56 4f 00 00 00 00 00 00 00 00 00 00 `  
`05 02 ff 0e 00 00 00 00`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 `  
`06 02 ff 01 00 00 00 00`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 `  
`55 43 20 20 20 20 20 20 20 20 00 00 00 00 00 00 00 00 00 00 00 00 00 00 # UC`  
`c9 20`   
`00 01 00 # Indirizzo nuova unità`  
`30 32 30 30 # 0200 versione espansione`  
`09 04 00 09 00 08`   
`50 45 52 53 49 41 4e 41 20 43 41 4d 45 52 49 4e 41 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`0a 04 00 09 00 04`   
`46 49 4e 45 53 54 52 41 20 43 41 4d 45 52 49 4e 41 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`0b 04 00 09 00 08`   
`50 45 52 53 49 41 4e 41 20 53 54 55 44 49 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`0c 04 00 09 00 04`   
`46 49 4e 45 53 54 52 41 20 53 54 55 44 49 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`0d 04 00 09 00 08`   
`50 45 52 53 49 41 4e 41 20 42 41 47 4e 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`0e 04 00 09 00 04`   
`46 49 4e 45 53 54 52 41 20 42 41 47 4e 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`0f 04 00 09 00 08`   
`50 45 52 53 49 41 4e 41 20 43 41 4d 45 52 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`10 04 00 09 00 04`   
`46 49 4e 45 53 54 52 41 20 43 41 4d 45 52 41 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`07 02 ff 00 00 00 00 00`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 `  
`08 02 ff` *`11`* `03 00 00 00 00`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 `  
`09 02 ff 14 00 00 00 00`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 `  
`00 00 00 00 00 00 00 00`   
`00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 `  
`00 00 00 00 00 00 00 00`   
`00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 `  
`00 00 00 00 00 00 00 00`   
`00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 `  
`45 50 20 30 31 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 # EP 01`  
`21 20`   
`00 02 00 # Indirizzo nuova unità`  
`30 32 30 30 # 0200 versione espansione`  
*`11`* `11 04 00 09 00 02`   
`50 4f 52 54 41 20 47 41 52 41 47 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`12 04` *`11`* `03 09 00 02`   
`56 4f 4c 20 47 41 52 41 47 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`13 04 00 09 00 02`   
`42 41 53 43 55 4c 41 4e 54 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`14 04 05 09 00 02`   
`50 45 44 4f 4e 41 4c 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 ff ff 00 `  
`15 04 00 09 00 02`   
`53 4f 54 54 4f 53 43 41 4c 41 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 `  
`16 02 07 09 00 ff`   
`50 4f 4d 50 45 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 `  
`00 00 00 09 00 01`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 `  
`00 00 00 09 00 01`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 `  
`0a 01 f2 14 00 00 00 00`   
`47 41 52 41 47 45 20 53 45 54 54 4f 52 45 20 41 54 54 49 56 4f 00 00 00 00 00 00 00 00 `  
`0b 02 ff` *`11`* `03 00 00 00 00`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 `  
`0c 02 ff 14 00 00 00 00`   
`2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 `  
`00 00 00 00 00 00 00 00`   
`00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 `  
`00 00 00 00 00 00 00 00`   
`00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 `  
`00 00 00 00 00 00 00 00 `  
`00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 `  
`45 50 20 30 32 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 # EP 02`  
`f2 16 `  
`ff ff 2c af # Checksum blocco`

## Keypads

Dati delle tastiere.

### Cattura stream

Offset TX	| Trasmissione	| Offset RX	| Ricezione	| Significato
----------------|---------------|---------------|---------------|------------
  | 01 55 55 00 00 00 00 52 ff 04 03	|	|	| KEYPADS
  |	|	| 16 | SYN
  |	|	| 01 55 55 01 00 8c 00 52 **01 00 30 34 31 30 00 00 01 09 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 00 00 00 09 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 06 ff 06 49 4e 47 52 45 53 53 4f 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 b0 00 02 00 30 32 30 30 00 00 01 09 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20** ec 0e 03
| 01 55 55 00 00 00 00 65 fe f1 03	|	|	| SEND
  |	|	| 16 | SYN
  |	|	| 01 55 55 01 01 56 00 52 **20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 00 00 00 09 00 01 2e 2e 2e 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 20 00 00 00 00 00 ff ff 00 06 ff 00 47 41 52 41 47 45 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 e5 00 ff ff e3 8b** ef 9f 03

### Struttura payload

Definizione del payload "Keypads":  
` `  

Offset	| Significato	| Note
--------|---------------|-----
0x00	| Indirizzo	| Indirizzo della tastiera (base 1)
0x01	| ?	|
0x02-0x05	| Versione	| ASCII
0x06-0x2b	| Primo ingresso della tastiera	| 38 byte, vedi [Input](#input)
0x2c-0x51	| Secondo ingresso della tastiera	| 38 byte, vedi [Input](#input)
0x52	| Bitmask abilitazioni	| GONG, ENTRY, EXIT, MASKING, FIRE, PANIC, HELP
0x53	| Bitmask settori associati	| LSB = settore 1
0x54	| Bitmask feature audio	| CAPABLE, ENABLED
0x55-0x6c	| Nome della tastiera	|
0x6d	| ?	| Va escluso dal calcolo del checksum di blocco (vedi [Input](#input) e nota in [Blocco B](#blocco-b)) — confermato su hardware reale
0x6e	| ?	| Sempre osservato a `0x00` nelle catture disponibili; il codice lo azzera comunque per simmetria col codice di Expansions, ma non risulta necessario
0x6f	| Seconda tastiera	| Si ripetono i campi precedenti
...	|	|

` `  
` `  

### Esempio payload

Esempio di cattura dati tastiere:  

`01 @ Address`  
`00`  
`30343130 # Version`  
`000001090001 # Ingresso 1`  
`2e2e2e202020202020202020202020202020202020202020`  
`0000000000ffff00`  
`000000090001 # Ingresso 2`  
`2e2e2e202020202020202020202020202020202020202020`  
`0000000000ffff00`  
`06 # Abilitazioni`  
`ff # Settori associati`  
`06 # Audio`  
`494e47524553534f00000000000000000000000000000000 # Name`  
`b000`  

`02 # Address`  
`00`  
`30323030 # Version`  
`000001090001 # Ingresso 1`  
`2e2e2e202020202020202020202020202020202020202020`  
`0000000000ffff00`  
`000000090001 # Ingresso 2`  
`2e2e2e202020202020202020202020202020202020202020`  
`0000000000ffff00`  
`06 # Abilitazioni`  
`ff # Settori associati`  
`00 # Audio`  
`474152414745000000000000000000000000000000000000 # Name`  
`e500`  

`ffffe38b # Checksum blocco`  

## Readers

Struttura di un reader (113 byte), letta in blocco con `READERS` (0x53) e scrivibile singolarmente con `READER PROGRAMMING` (0x93, non verificato su hardware reale — vedi [Tipologie di comando](#tipologie-di-comando)).

### Struttura payload

Offset	| Significato	| Note
--------|---------------|-----
0x00	| Indirizzo bus	| Identifica il reader anche in scrittura singola (non c'è un wrapper `SingleReader` separato)
0x01-0x05	| ?	| Non mappato da nessun campo del DTO
0x06-0x2b	| Primo ingresso del reader	| 38 byte, vedi [Input](#input)
0x2c-0x51	| Secondo ingresso del reader	| 38 byte, vedi [Input](#input)
0x52	| LED 1	| Partizione associata (`ElkrommFacade.Partition`), `0x00` = non usato
0x53	| LED 2	| Partizione associata
0x54	| LED 3	| Partizione associata
0x55	| LED 4	| Partizione associata
0x56	| Bitmask abilitazioni	| `Reader.Enablings`: solo `MASKING` (0x01) noto
0x57-0x6e	| Nome	| 24 byte
0x6f-0x70	| ?	| Non mappato da nessun campo del DTO. Azzerato in scrittura per analogia con [Expansions](#blocco-b)/[Keypads](#keypads), **non verificato su hardware reale** (l'autore non possiede reader fisici) — per questo il checksum di blocco resta un warning, non un'eccezione, su questa struttura

## Keypad programming

Scrittura parametri singola tastiera

### Struttura payload

Vedi [Keypads](#keypads), offset 0x00-0x6e. L'indirizzo della singola tastiera è entrocontenuto all'offset relativo 0x00.

Dati keypad:

`Dumping KEYPAD_PROGRAMMING, payload size: 111`  
`0000: 01 00 30 34 31 30 00 00  01 09 00 01 2e 2e 2e 20   ..0410.. .......  `  
`0010: 20 20 20 20 20 20 20 20  20 20 20 20 20 20 20 20                     `  
`0020: 20 20 20 20 00 00 00 00  00 ff ff 00 00 00 00 09       .... .￿￿..... `  
`0030: 00 01 2e 2e 2e 20 20 20  20 20 20 20 20 20 20 20   .....             `  
`0040: 20 20 20 20 20 20 20 20  20 20 00 00 00 00 00 ff              .....￿ `  
`0050: ff 00 07 ff 06 49 4e 47  52 45 53 53 4f 00 00 00   ￿..￿.ING RESSO... `  
`0060: 00 00 00 00 00 00 00 00  00 00 00 00 00 00 00      ........ .......`  

## Ringraziamenti

Claude di Anthrop\c per l'aggiunta delle strutture dei vari payload, l'indice, i riferimenti ed altro.
Basato su un lavoro embrionale dell'autore.
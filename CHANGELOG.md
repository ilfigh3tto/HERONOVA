# Registro delle modifiche

## 0.7.1

- Legacy of Heroes diventa **HERONOVA**. Nuova icona in Forge, nuovo nome nella scheda creativa e nei comandi.
- Nessuna modifica ai poteri o ai dati del mondo: l'identificativo interno rimane `legacyheroes`.
- Sostituisci il vecchio pacchetto, non installarli insieme. Aggiorna anche il server e conserva un backup del mondo.

**English** — Legacy of Heroes is now HERONOVA. New Forge icon, creative tab and key category names. Same internal ID and gameplay. Back up your world, replace the old mod on both client and server and keep GeckoLib installed.

## 0.7.0

### Spazio
- Oltre quota 360 Iron Man (armatura completa) e Thor lasciano l'atmosfera e arrivano in orbita. Doctor Strange ci arriva solo con un portale.
- Due pianeti da esplorare: **Vetria**, gravità leggera, cristalli e un osservatorio con scorte; **Ferralto**, gravità pesante, vene di uru e una miniera.
- In Survival serve il casco di Iron Man, il costume di Thor o la magia di Strange per respirare.

### Forgia stellare
- La stella con gli anelli porta all'officina. Il fabbro forgia **Stormbreaker** solo per Thor, con 9 lingotti di uru.
- Scena dedicata, visibile solo a chi è nella sala: paratie, luce della stella, fusione e arma che si solleva fino alla mano. Se si interrompe, l'uru torna indietro.
- La ricetta di Stormbreaker sul banco da lavoro è stata tolta. Le armi già possedute restano.

### Compatibilità
- Aggiorna insieme server e client. Fai un backup del mondo prima di aggiornare.

## 0.6.0

- Mjolnir cade dai temporali e rimane nel mondo: niente raccolta automatica, nemmeno lasciandolo cadere con Q. Prima presa degna: fulmine e costume di Thor.
- Valore persistente da 0 a 100; consulta `/valore`. Incursioni, difesa di villici, cure e boss premiano; uccidere innocenti penalizza. I crateri rispettano `mobGriefing`.
- Incarichi Survival presso fabbricanti di frecce, bibliotecari e chierici; ricompense individuali senza sostituire gli scambi normali.

## 0.5.0

### Equipaggiamento e volo
- Passerella modulare da uno a quattro moduli, con tre posti condivisi. Tre reattori impiantabili, tossicità del palladio e nuovo elemento.
- **B** richiede un reattore impiantato. **K** gestisce gli altri costumi e la trasformazione gamma. XLII e XLIII volano a pezzi, altre armature si aprono intere. Nuovi dettagli 3D e visiera.
- Tieni **C** per caricare il raggio. Scie sull'acqua, crepe temporanee e atterraggi differenziati. Schianto elettrico con **Z**, bonus con due armi in mano.
- Dondolio con tasto destro, arrampicata animata. Salto gamma con spazio, corsa e passi pesanti.

### Magia e multiplayer
- **G** per otto incantesimi a combinazione. Proiezioni, portali con anteprima, chiusura con **V**, selezione con Maiusc + rotella e lancio con Maiusc + V.
- Anteprima limitata per distanza, dati condivisi tra osservatori. Con shader attivi il portale usa un vortice invece della vista remota.
- Forge 1.20.1, Java 17 e GeckoLib 4.8.6. Aggiorna insieme server e client. Fai un backup del mondo prima di aggiornare.

## 0.4.0

### Nuovi eroi
- **Spider-Man**: ragnatele, dondolio con fisica da pendolo, arrampicata sui muri, granata, senso di ragno, raffica acrobatica.
- **Doctor Strange**: mandala, esplosione mistica, scudi dei Serafini, fasce di Cyttorak, copie di Ikonn, Gemma del Tempo e
  portali verso qualunque mondo o coordinata. Vola con il Mantello della Levitazione.
- **Hulk**: trasformazione animata dopo il siero gamma, barra della rabbia, battito di mani, massi, super salto, World Breaker.

### Novità
- **Attacchi con R**: tieni premuto R, clic sinistro per il leggero e destro per il pesante. Più carichi, più fa male (fino a +50%).
- **Menu della piattaforma**: tre armature impilate, con vestizione automatica della prima o dell'ultima appena ci sali.
  Se scendi a metà, il lavoro riprende da dove era rimasto.
- **Passerella**: piattaforme affiancate si uniscono, e i bracci lavorano mentre cammini.
- **Bracci robotici** ridisegnati: più sottili, con pistoni, cavi, pinze e trapani, e movimenti continui.
- **Ogni pezzo funziona da solo**: una mano spara, due stivali volano (piano e sbandando), unibeam solo con il busto, HUD solo
  con il casco. I pezzi arrivano in ordine casuale, il casco per ultimo.
- **Pilota automatico**: le Mark 8-41, 43, 45-47 e 49 arrivano intere e si aprono. Con N ne esci e restano in piedi: puoi ordinare
  di venire, stare ferme, seguirti, difenderti o tornare a casa.
- **Teche per armature**: la casa di ogni armatura. Escono, aggirano gli ostacoli e ti raggiungono; poi ci ritornano.
- **Suoni originali**: propulsori (diversi dentro e fuori dal casco), repulsori, bracci, naniti, ragnatele, magia, Hulk.
- **Schede della creativa** ordinate: due armature per riga con la casella centrale libera, oggetti divisi per argomento.
- Nuova icona della piattaforma nell'inventario.

### Cambiato
- Le Mark II, III, IV e VI si mettono e si tolgono **solo** con la piattaforma, anche con gli impianti e in creativa.
- Nuovi tasti per Iron Man: C unibeam, V visiera, B armatura, N esci e ordini. Per Thor: Z tuono a terra, X arma, C tempesta,
  V Bifrost, B costume, N Forza di Odino.

### Corretto
- La testa non gira più su sé stessa durante l'atterraggio.
- La visiera resta aperta: tenendo premuto V si apriva e si richiudeva da sola.

### Compatibilità
- Client e server devono avere la stessa versione della mod.

## 0.3.0

### Novità
- **Piattaforma di vestizione da 3x3 blocchi**: dalle botole escono quattro bracci robotici che montano (e smontano)
  l'armatura pezzo per pezzo, con saldature e scansione del corpo.
- **Nanotecnologia animata**: lo sciame parte dal reattore e copre tutto il corpo, anche in prima persona. Il casco delle
  Mark 50 e 85 si scioglie invece di aprirsi.
- **Pezzi in volo** con il proprio propulsore: virano, frenano, si allineano e scattano al loro posto.
- **Propulsori** con fiamma a più strati che cresce con la spinta; corpo che si inclina in virata.
- **Atterraggio da supereroe**: ginocchio e pugno a terra, polvere, onda d'urto e scossone.
- **Pose** per volo, repulsore, unibeam, fulmini e carica; le armature piegano gomiti e ginocchia.
- **Forza di Odino** per Thor: sovraccarico con l'arma al cielo, fulmini ramificati e dorati, occhi accesi.
- **Bifrost con schermata**: mondi, coordinate esatte, mete salvate, casa e ultima partenza. Raggio e cerchio di rune.
- **Macchinari animati**: anelli di plasma sul Reattore Arc, ologramma e stampa laser sul Fabbricatore.
- Texture delle armature a risoluzione doppia, con giunti, bordi e rivetti.

### Cambiato
- **B** indossa, richiama o toglie l'armatura: ricorda l'ultimo costume indossato. **N** è la visiera.
- Con gli impianti sottocutanei anche le Mark II, III, IV e VI si richiamano da lontano.
- I nomi dei poteri compaiono quando indossi un costume e tenendo premuto Alt.
- "Dio del Tuono" diventa la Forza di Odino.

### Corretto
- In prima persona il guanto appariva rimpicciolito finché non ci si guardava da fuori.

### Compatibilità
- Le piattaforme già posate restano da un blocco: rompile e riposale per averle da 3x3.
- Client e server devono avere la stessa versione della mod.

## 0.2.0

### Iron Man
- 51 armature: Mark 1-50 e Mark 85, con modello, colori, energia, velocità e poteri propri.
- Sette modi di indossarle: a mano, piattaforma, valigetta, bracciali, impianti sottocutanei, lancio dall'orbita, naniti.
- Fabbricatore Stark, Piattaforma di vestizione e sala delle armature con anteprima 3D.
- 27 poteri, tra cui micromissili a ricerca, laser rotante, occultamento, scudi, martello pneumatico e protocollo House Party.
- HUD dentro il casco: energia, bussola, quota, velocità, bersaglio e minacce. J.A.R.V.I.S. fino alla Mark 44, poi F.R.I.D.A.Y.
- Difetti fedeli ai film: la Mark I non vola, la Mark II ghiaccia ad alta quota.

### Thor
- Stormbreaker, Bifrost, richiamo dell'arma e Dio del Tuono.

### Per tutti gli eroi
- Icone dei poteri in basso a destra con la lettera del tasto e il tempo di ricarica.
- Nuovi tasti: Z, X, C, V, B, N.

### Compatibilità
- I pezzi "iron_man" della versione 0.1.0 diventano la Mark III.

## 0.1.0

- Prima versione: Iron Man Mark III, Thor, Mjolnir, Reattore Arc, palladio, titanio e uru.

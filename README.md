# Java NFT Art Generator

A desktop NFT artwork generator built with Java Swing and standard Java libraries.
It combines image traits from folders, applies weighted randomness, prevents duplicate
trait combinations, and exports PNG artwork with JSON metadata.

## Requirements
- JDK 17 or later
- No external libraries or database required

## Run

From the project root:

**Windows PowerShell / Command Prompt**
```powershell
javac -d out src\Main.java
java -cp out Main
```

**macOS / Linux**
```bash
javac -d out src/Main.java
java -cp out Main
```

On Windows, you can also double-click `run.bat`.

## Add your image assets

Put image files inside one folder per trait layer under `assets/`. Example:

```text
assets/
├── layers.txt
├── Background/
│   ├── Blue.png
│   └── Sunset.png
├── Character/
│   ├── Robot.png
│   └── Alien.png
├── Clothes/
│   ├── Hoodie.png
│   └── Suit.png
├── Eyes/
│   ├── Green.png
│   └── Laser.png
└── Accessories/
    ├── Cap.png
    └── Crown.png
```

Use transparent PNGs for layers that should overlay other layers. The first layer listed
in `layers.txt` is drawn at the bottom; each following layer is drawn over the previous
one. If a folder is not listed, it is added after the listed folders. If `layers.txt`
is absent, folders are processed alphabetically.

**Image sizing:** use a consistent canvas size (for example, 1000 x 1000 pixels) for
all traits. Each image is centered on the canvas of the first layer. The program does
not automatically understand anatomy or semantic compatibility; meaningful results
come from preparing compatible traits and choosing the correct layer order.

## Rarity weights

By default, every image has weight 1. To make a trait less common or more common,
add `__weight-N` before the file extension:

- `Common_Hoodie__weight-10.png` - weight 10
- `Golden_Crown__weight-1.png` - weight 1

A lower weight makes a trait less likely. Weights affect selection probability, not
the uniqueness rule.

## Generate a collection
1. Run the application.
2. Select your assets folder and output folder.
3. Enter how many NFTs you want.
4. Click **Generate NFT Collection**.

For every NFT, the program creates:
- `0001.png` - composite artwork
- `0001.json` - metadata with name, description, image filename, edition and attributes

The generator prevents duplicate combinations within a generation run. The maximum
number of possible combinations is the product of the number of images in each layer.

## NFT / blockchain note
This application generates artwork and metadata files; it does **not** mint tokens,
create a wallet, upload files to IPFS, or deploy a smart contract. To create an actual
NFT, you must upload the artwork and metadata to a storage service such as IPFS and
mint it through a compatible blockchain marketplace or smart contract. Check licensing
and ownership rights for every image asset you use.

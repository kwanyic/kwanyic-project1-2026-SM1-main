package game;
import bagel.AbstractGame;
import bagel.Font;
import bagel.Image;
import bagel.Input;
import bagel.util.Colour;
import bagel.DrawOptions;
import bagel.Keys;
import bagel.util.Point;
import bagel.util.Rectangle;
import java.util.Properties;
import java.util.ArrayList;

/**
 * Main game class that manages initialising the screens and game objects */
public class ShadowAliens extends AbstractGame {
    private static Properties gameProps;
    public static double screenWidth;
    public static double screenHeight;
    private Player player;
    private Wave wave;
    private Text text;
    private Pause pause;
    private ArrayList<Enemy> enemies;
    private ArrayList<Projectile> projectiles;
    private ArrayList<Explosion> explosions;
    private boolean reset;
    private boolean invincible;

    // variables to store timescale factors F and G
    private int fFactor;
    private int gFactor;
    // variable to track the current frame in game
    private int frameNum;


    public ShadowAliens(Properties gameProps) {
        super(Integer.parseInt(gameProps.getProperty("window.width")),
                Integer.parseInt(gameProps.getProperty("window.height")),
                "Shadow Aliens");
        ShadowAliens.gameProps = gameProps;
        screenWidth = Integer.parseInt(gameProps.getProperty("window.width"));
        screenHeight = Integer.parseInt(gameProps.getProperty("window.height"));
        frameNum = 0;
        player = new Player(gameProps);
        wave = new Wave(gameProps);
        text = new Text(gameProps);
        enemies = new ArrayList<>();
        createEnemies();
        projectiles = new ArrayList<>();
        explosions = new ArrayList<>();
        reset = false;
        invincible = false;
        fFactor = 1;
        gFactor = 1;
        pause = new Pause(gameProps);
    }
    /* ---------------------------------------------------------------------------------------------------------*/

    public static void main(String[] args) {

        String path = System.getProperty("gameData");
        if (path==null) {
            path = "gameData.properties";
        }
        Properties gameProps = IOUtils.readPropertiesFile(path);
        ShadowAliens game = new ShadowAliens(gameProps);
        game.run();
    }
    /* ---------------------------------------------------------------------------------------------------------*/
    /**
     * Run and render the next frame.
     * @param input The current mouse/keyboard input.
     */

    @Override
    protected void update(Input input) {

        pause.pauseCheck(input);

        // update dev-mode controls regardless of pause state
        controls(input);
        if (reset) {
            resetGame();
        }

        // only allow for player actions and collisions if the game is not paused
        if (!pause.isPaused) {
            player.movement(input);
            player.shooting(input);
            shipCollision();
            projectileCollision();
        }

        // display current wave, player lives, score and position regardless of pause state
        player.displayLives();
        player.displayScore();
        wave.displayWave();
        player.displayMovement();


        /** draw viable enemies, explosions and
         * projectiles regardless of pause state */

        for (int i = 0; i < enemies.size(); i++) {
            if (!enemies.get(i).destroyed && enemies.get(i).arrivalTime <= frameNum) {
                enemies.get(i).drawEnemy();
                // only allow enemy to move if game is not paused
                if (!pause.isPaused) {
                    enemies.get(i).moveEnemy();
                }
            }
        }

        for (int i = 0; i < explosions.size(); i++) {
            if (!explosions.get(i).destroyed) {
                explosions.get(i).drawExplosion();
                // only keep explosion timer running if game is not paused
                if (!pause.isPaused) {
                    explosions.get(i).moveExplosion();
                }
            }
        }

        for (int i = 0; i < projectiles.size(); i++) {
            if (projectiles.get(i).firing) {
                projectiles.get(i).drawProjectile();
                // only allow projectile to move if game is not paused
                if (!pause.isPaused) {
                    projectiles.get(i).moveProjectile();
                }
            }
        }

        if (pause.isPaused) {
            pause.displayPauseScreen();
        }

        // only keep viable enemies, projectiles and explosions, removing unviable ones from game
        cleanEnemies();
        cleanProjectiles();
        cleanExplosions();

        if (player.lives <= 0) {
            System.exit(0);
        }

        // increment frame number only if game is not paused
        if (!pause.isPaused) {
            frameNum++;
        }
    }
    /* ---------------------------------------------------------------------------------------------------------*/
    /** Central Classes **/

    /* class to handle player operations */
    public class Player {

        public int lives;
        private Image livesImage;
        private double livesX;
        private double livesY;
        private double gap;

        public int score;
        public double shipY;
        public double shipX;
        private Image shipImage;

        private int speed;
        private double shootCooldown;
        private double timer;

        public Player(Properties gameProps) {

            lives = Integer.parseInt(gameProps.getProperty("player.initialLives"));
            livesImage = new Image(gameProps.getProperty("playerLives.image"));
            String[] startPos = gameProps.getProperty("playerLives.startPosition").split(",");
            livesX = Double.parseDouble(startPos[0]);
            livesY = Double.parseDouble(startPos[1]);
            gap = Double.parseDouble(gameProps.getProperty("playerLives.gap"));

            score = 0;
            shipImage = new Image(gameProps.getProperty("player.image"));
            shipX = screenWidth / 2;
            shipY = Double.parseDouble(gameProps.getProperty("player.posY"));

            speed = Integer.parseInt(gameProps.getProperty("player.speed"));
            shootCooldown = Double.parseDouble(gameProps.getProperty("player.shootCooldown"));
            timer = 0;
        }

        public void displayLives() {
            // variable that is altered to reflect the new x coordinate for each 'life image'
            double x = livesX;

            for (int i = 0; i < lives; i++) {
                livesImage.draw(x, livesY);
                x += gap;
            }
        }

        public void displayScore() {
            String s = gameProps.getProperty("score.text") + " " + Integer.toString(score);
            String[] pos = gameProps.getProperty("score.pos").split(",");
            double x = Double.parseDouble(pos[0]);
            double y = Double.parseDouble(pos[1]);
            text.displayText(s, x, y);
        }

        /* alters horizontal position of ship according to player input */
        public void movement(Input input) {

            boolean l = input.isDown(Keys.A);
            boolean r = input.isDown(Keys.D);
            if (l && !r) {
                shipX -= ((double)gFactor/fFactor)*speed;
            }
            if (r && !l) {
                shipX += ((double)gFactor/fFactor)*speed;
            }

            // ensure that player ship stays on screen
            double imageWidth = shipImage.getWidth();
            if (shipX < imageWidth / 2) {
                shipX = imageWidth / 2;
            } else if (shipX > screenWidth - imageWidth / 2) {
                shipX = screenWidth - imageWidth / 2;
            }
        }

        public void displayMovement() {
            shipImage.draw(shipX, shipY);
        }

        /* creates new projectile objects according to player input */
        public void shooting(Input input) {

            // timer is decremented based on current timescale
            if (timer > 0) {
                timer-=((double)gFactor/fFactor);
            }
            if (timer <=0 && input.wasPressed(Keys.SPACE)) {
                // reset timer if player shoots
                timer = shootCooldown;

                Projectile p = new Projectile(gameProps, shipX, shipY);
                projectiles.add(p);
            }
        }
    }


    /* class to handle enemy operations */
    public class Enemy {
        private Image image;
        private int speed;
        private int arrivalTime;
        private double x;
        private double y;
        public boolean destroyed;

        public Enemy(Properties gameProps, int num) {
            destroyed = false;
            image = new Image(gameProps.getProperty("enemy.image"));
            arrivalTime = Integer.parseInt(gameProps.getProperty("enemy." + num +
                    ".arrivalTime"));
            speed = Integer.parseInt(gameProps.getProperty("enemy." + num +
                    ".movementSpeed"));
            x = Double.parseDouble(gameProps.getProperty("enemy." + num +
                    ".posX"));

            // ensure enemy initially is above and not on screen
            y = -image.getHeight() / 2;
        }

        public void drawEnemy() {
            if (!destroyed) {
                image.draw(x, y);
            }
        }

        public void moveEnemy() {
            if (!destroyed) {
                // move enemy at pace of current timescale
                y += ((double) gFactor / fFactor) * speed;

                // if enemy is below and not on screen, classify enemy as destroyed
                if (y >= screenHeight + image.getHeight() / 2) {
                    destroyed = true;
                }
            }
        }
    }


    /* class to handle projectile operations */
    public class Projectile {
        private Image image;
        private double x;
        private double y;
        private int speed;
        private boolean firing;

        public Projectile(Properties gameProps, double xPos, double yPos) {
            image = new Image(gameProps.getProperty("projectile.image"));
            speed = Integer.parseInt(gameProps.getProperty("projectile.movementSpeed"));
            firing = true;
            x = xPos;
            y = yPos;
        }

        public void drawProjectile() {
            if (firing) {
                image.draw(x, y);
            }
        }

        public void moveProjectile() {
            if (firing) {
                // move projectile at pace of current timescale
                y -= ((double)gFactor/fFactor)*speed;

                // if projectile position is above and not on screen, alter firing status
                if (y <= -image.getHeight() / 2) {
                    firing = false;
                }
            }
        }
    }

    /* class to handle explosion operations */
    public class Explosion {
        private Image image;
        private double duration;
        private double x;
        private double y;
        public boolean destroyed;

        public Explosion(Properties gameProps, double xPos, double yPos) {
            image = new Image(gameProps.getProperty("explosion.image"));
            duration = Double.parseDouble(gameProps.getProperty("explosion.duration"));
            destroyed = false;
            x = xPos;
            y = yPos;
        }

        public void drawExplosion() {
            if (!destroyed) {
                image.draw(x, y);
            }
        }

        public void moveExplosion() {
            if (!destroyed) {
                // alter duration of explosion according to current timescale
                duration-=((double)gFactor/fFactor);

                if (duration<=0) {
                    destroyed = true;
                }
            }
        }
    }
    /* ---------------------------------------------------------------------------------------------------------*/
    /** Secondary Classes **/

    /* Handles pause screen operations */
    public class Pause {
        private boolean isPaused;
        // stores horizontal coordinate of the middle of the screen
        private double x;
        private String title;
        private double titlePosY;
        private int titleSize;
        private ArrayList<String> controls;
        private double controlsStartY;
        private double controlsRowGap;
        private String timescaleText;
        private double timescaleX;
        private double timescaleY;
        // stores the game's current timescale value as a string
        private String timescaleNum;

        public Pause(Properties gameProps) {
            isPaused = false;
            x = screenWidth / 2;
            title = gameProps.getProperty("pausedTitle.text");
            titlePosY = Double.parseDouble(gameProps.getProperty("pausedTitle.posY"));
            titleSize = Integer.parseInt(gameProps.getProperty("pausedTitle.size"));
            controls = new ArrayList<>();
            String[] controlsList = gameProps.getProperty("controlsList.text").split(",");
            for (int i = 0; i < controlsList.length; i++) {
                controls.add(controlsList[i]);
            }
            controlsStartY = Double.parseDouble(gameProps.getProperty("controlsList.startPosY"));
            controlsRowGap = Double.parseDouble(gameProps.getProperty("controlsList.rowGap"));
            timescaleText = gameProps.getProperty("timescale.text");
            timescaleX = Double.parseDouble(gameProps.getProperty("timescale.pos").split(",")[0]);
            timescaleY = Double.parseDouble(gameProps.getProperty("timescale.pos").split(",")[1]);
            timescaleNum = "";
        }

        public void pauseCheck(Input input) {
            if (input.wasPressed(Keys.ESCAPE)) {
                isPaused = !isPaused;
            }
        }

        /* simplifies current game timescale, storing this as a string in variable 'timescaleNum' */
        public void prepTimescale() {
            // find greatest common denominator between G factor and F factor
            int a = gFactor;
            int b = fFactor;
            while (b != 0) {
                int c = b;
                b = a % b;
                a = c;
            }
            // use greatest common denominator 'a' to simplify numerator and denominator
            int num = gFactor / a;
            int den = fFactor / a;

            if (den == 1) {
                timescaleNum = Integer.toString(num);
            } else {
                timescaleNum = Integer.toString(num) + " / " + Integer.toString(den);
            }
        }

        /* handles displaying all text associated with the Pause Screen */
        public void displayPauseScreen() {
            // update 'timescaleNum'. Initialise String 'timescale' to store text that will be displayed
            prepTimescale();
            String timescale = timescaleText + " " + timescaleNum;

            // dummy variable to store half of the width of text, used to ensure centred text
            double shiftX;

            text.changeSize(titleSize);
            shiftX = text.font.getWidth(title) / 2;
            text.displayText(title, x - shiftX, titlePosY);
            text.resetSize();
            double y = controlsStartY;
            for (int i = 0; i < controls.size(); i++) {
                shiftX = text.font.getWidth(controls.get(i)) / 2;
                text.displayText(controls.get(i), x - shiftX, y);
                // move y coordinate down separate all text by row gap
                y += controlsRowGap;
            }
            text.displayText(timescale, timescaleX, timescaleY);
        }
    }

    /* class to handle text displays on game screen */
    public class Text {
        private Font font;
        private DrawOptions options;
        // stores default text size
        private int initialSize;

        public Text(Properties gameProps) {
            initialSize = Integer.parseInt(gameProps.getProperty("text.size"));
            font = new Font(gameProps.getProperty("text.font"), initialSize);
            String[] colours = gameProps.getProperty("text.colour").split(",");
            Colour colour = new Colour(
                    Double.parseDouble(colours[0]),
                    Double.parseDouble(colours[1]),
                    Double.parseDouble(colours[2]));
            options = new DrawOptions();
            options.setBlendColour(colour);
        }

        public void changeSize(int size) {
            font = new Font(gameProps.getProperty("text.font"), size);
        }

        public void resetSize() {
            font = new Font(gameProps.getProperty("text.font"), initialSize);
        }

        public void displayText(String s, double x, double y) {
            font.drawString(s, x, y, options);
        }
    }


    /* class to handle wave display on game screen */
    public class Wave {
        private String string;
        private double x;
        private double y;

        public Wave(Properties gameProps) {
            String waveNum = " 1";
            string = gameProps.getProperty("wave.text") + waveNum;
            String[] wavePos = gameProps.getProperty("wave.pos").split(",");
            x = Double.parseDouble(wavePos[0]);
            y = Double.parseDouble(wavePos[1]);
        }

        public void displayWave() {
            text.displayText(string, x, y);
        }
    }
    /* ---------------------------------------------------------------------------------------------------------*/
    /** Collision and Dev-Mode Control Methods in ShadowAliens Class **/

    /* tracks player and enemy collisions, accordingly updating player and enemy info */
    public void shipCollision() {
        // create naive rectangle bounding box for player and viable enemies
        Rectangle pRec = player.shipImage.getBoundingBoxAt(new Point(player.shipX, player.shipY));
        for (int i = 0; i < enemies.size(); i++) {
            if (enemies.get(i).arrivalTime <= frameNum && !enemies.get(i).destroyed) {
                Rectangle eRec = enemies.get(i).image.getBoundingBoxAt(new Point(enemies.get(i).x, enemies.get(i).y));
                if (eRec.intersects(pRec)) {

                    // ensure lives are only lost if invincible mode is off
                    if (!invincible) {
                        player.lives--;
                    }
                    enemies.get(i).destroyed = true;
                }
            }
        }
    }

    /* tracks projectile and enemy collisions, accordingly updating projectile and enemy info */
    public void projectileCollision() {

        // create naive rectangle bounding box for viable enemies and viable projectiles
        for (int i = 0; i < enemies.size(); i++) {
            if (!enemies.get(i).destroyed && enemies.get(i).arrivalTime <= frameNum) {
                Rectangle eRec = enemies.get(i).image.getBoundingBoxAt(new
                        Point(enemies.get(i).x, enemies.get(i).y));
                for (int j = 0; j < projectiles.size(); j++) {
                    if (projectiles.get(j).firing) {
                        Rectangle pRec = projectiles.get(j).image.getBoundingBoxAt(new
                                Point(projectiles.get(j).x, projectiles.get(j).y));

                        if (pRec.intersects(eRec)) {
                            enemies.get(i).destroyed = true;
                            projectiles.get(j).firing = false;
                            player.score++;

                            // If collision occurs, add a new Explosion object to explosions ArrayList
                            Explosion e = new Explosion(gameProps, enemies.get(i).x, enemies.get(i).y);
                            explosions.add(e);
                            break;
                        }
                    }
                }
            }
        }
    }

    public void controls(Input input) {
        if (input.wasPressed(Keys.G) && gFactor < 10) {
            gFactor++;
        }
        if (input.wasPressed(Keys.F) && fFactor < 10) {
            fFactor++;
        }
        if (input.wasPressed(Keys.I)) {
            invincible = !invincible;
        }
        if (input.wasPressed(Keys.R)) {
            reset = true;
        }
    }

    public void resetGame() {
        player.lives = Integer.parseInt(gameProps.getProperty("player.initialLives"));
        player.shipX = screenWidth / 2;
        player.shipY = Double.parseDouble(gameProps.getProperty("player.posY"));
        frameNum = 0;
        enemies.clear();
        createEnemies();
        projectiles.clear();
        explosions.clear();
        gFactor = 1;
        fFactor = 1;
        invincible = false;
        pause.isPaused = false;
        reset = false;
    }
    /* ---------------------------------------------------------------------------------------------------------*/
    /** Secondary Methods in ShadowAliens Class **/

    /* initialises ArrayList enemies from input information */
    public void createEnemies() {
        int i = 0;
        while (gameProps.getProperty("enemy." + i + ".arrivalTime") != null) {
            enemies.add(new Enemy(gameProps, i));
            i++;
        }
    }

    /**
     * The following methods ensure only viable projectiles,
     * enemies and explosions remain in the game
     * */

    public void cleanProjectiles() {
        for (int i = 0; i < projectiles.size(); i++) {
            if (!projectiles.get(i).firing) {
                projectiles.remove(i);
                i--;
            }
        }
    }

    public void cleanEnemies() {
        for (int i = 0; i < enemies.size(); i++) {
            if (enemies.get(i).destroyed) {
                enemies.remove(i);
                i--;
            }
        }
    }

    public void cleanExplosions() {
        for (int i = 0; i < explosions.size(); i++) {
            if (explosions.get(i).destroyed) {
                explosions.remove(i);
                i--;
            }
        }
    }
}
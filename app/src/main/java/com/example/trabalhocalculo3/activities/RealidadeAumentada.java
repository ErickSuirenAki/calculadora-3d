package com.example.trabalhocalculo3.activities;

import android.Manifest;
import android.content.pm.PackageManager;
import android.opengl.GLES11Ext;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Button;
import android.net.Uri;
import android.view.ViewConfiguration;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.example.trabalhocalculo3.R;
import com.example.trabalhocalculo3.graphics.Sphere;
import com.example.trabalhocalculo3.mathMotor.MassCalculator;
import com.example.trabalhocalculo3.mesh.Mesh3D;
import com.example.trabalhocalculo3.graphics.ModelShaders;
import com.example.trabalhocalculo3.mesh.MeshImporter;
import com.example.trabalhocalculo3.util.StlFilePicker;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.app.ActivityCompat;

import com.google.ar.core.Anchor;
import com.google.ar.core.ArCoreApk;
import com.google.ar.core.Camera;
import com.google.ar.core.CameraConfig;
import com.google.ar.core.CameraConfigFilter;
import java.util.EnumSet;
import com.google.ar.core.Config;
import com.google.ar.core.Coordinates2d;
import com.google.ar.core.Frame;
import com.google.ar.core.HitResult;
import com.google.ar.core.InstantPlacementPoint;
import com.google.ar.core.Plane;
import com.google.ar.core.Session;
import com.google.ar.core.TrackingState;
import com.google.ar.core.exceptions.CameraNotAvailableException;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.Objects;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class RealidadeAumentada extends AppCompatActivity {

    private enum PlacementState {
        NO_MODEL, IMPORTING, AWAITING_PLACEMENT, PROVISIONAL, CONFIRMED;

        boolean allowsPlacement() {
            return this == AWAITING_PLACEMENT || this == PROVISIONAL;
        }
    }

    private static final int CAMERA_PERMISSION = 100;
    private Session session;
    private GLSurfaceView surfaceView;
    private ArRenderer renderer;
    private boolean installRequested = true;

    private final ExecutorService importer = Executors.newSingleThreadExecutor();
    private TextView instructions;
    private Button importButton;
    private View placementActions;
    private Button confirmButton;
    private Button removeButton;
    private Button repositionButton;
    private PlacementState uiState = PlacementState.NO_MODEL;
    private PlacementState rendererState = PlacementState.NO_MODEL;
    private int placementMessage = R.string.ar_no_model;
    private String trackingWarning;
    private String importError;
    private boolean canConfirm;
    private volatile boolean placementActionPending;
    private float touchStartX, touchStartY;
    private boolean moved;
    private float lastTouchX, lastTouchY;
    private boolean multiTouch;
    private CheckBox checkCenterOfMass;
    private Toolbar toolbar;
    private final ActivityResultLauncher<String[]> openStl = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                String[] units = {"Milímetros (mm)", "Centímetros (cm)", "Metros (m)"};
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Unidade do arquivo STL")
                        .setSingleChoiceItems(units, 0, null)
                        .setPositiveButton("Importar", (dialog, which) -> {
                            int selected = ((androidx.appcompat.app.AlertDialog) dialog)
                                    .getListView().getCheckedItemPosition();
                            importModel(uri, new double[]{0.001, 0.01, 1.0}[selected]);
                        })
                        .setNegativeButton("Cancelar", null).show();
            });

    private void importModel(Uri uri, double metersPerUnit) {
        uiState = PlacementState.IMPORTING;
        importError = null;
        updateInterface();
        importer.execute(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                Mesh3D mesh = MeshImporter.importStl(input);
                float[] vertices = mesh.getPositions();
                if (vertices == null || vertices.length == 0 || vertices.length % 9 != 0)
                    throw new IllegalArgumentException("Arquivo STL vazio ou inválido.");
                float[] center = mesh.getCenter();
                float minZ = Float.POSITIVE_INFINITY;
                for (int i = 2; i < vertices.length; i += 3) minZ = Math.min(minZ, vertices[i]);
                double[] centerMass = MassCalculator.computeCenterOfMass(mesh);

                float[] centerMassAR = new float[]{
                        (float) ((centerMass[0] - center[0]) * metersPerUnit),
                        (float) ((centerMass[2] - minZ) * metersPerUnit),
                        (float) (-(centerMass[1] - center[1]) * metersPerUnit)
                };
                float[] positions = new float[vertices.length];
                for (int i = 0; i < vertices.length; i += 3) {
                    positions[i] = (float) ((vertices[i] - center[0]) * metersPerUnit);
                    positions[i + 1] = (float) ((vertices[i + 2] - minZ) * metersPerUnit);
                    positions[i + 2] = (float) (-(vertices[i + 1] - center[1]) * metersPerUnit);
                }
                if (!(mesh.getBoundingRadius() > 0))
                    throw new IllegalArgumentException("O modelo não possui dimensões válidas.");
                float[] sourceNormals = mesh.getNormals();
                float[] normals = new float[positions.length];
                if (sourceNormals == null || sourceNormals.length != positions.length)
                    throw new IllegalArgumentException("O modelo não possui normais válidas.");
                for (int i = 0; i < normals.length; i += 3) {
                    normals[i] = sourceNormals[i];
                    normals[i + 1] = sourceNormals[i + 2];
                    normals[i + 2] = -sourceNormals[i + 1];
                }
                FloatBuffer data = ArRenderer.buffer(positions);
                FloatBuffer normalData = ArRenderer.buffer(normals);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    surfaceView.queueEvent(() -> {
                        renderer.setModel(data, normalData, positions.length / 3, centerMassAR);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            checkCenterOfMass.setChecked(false);
                            uiState = rendererState;
                            updateInterface();
                        });
                    });
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    uiState = rendererState;
                    importError = "Não foi possível importar o STL. " + e.getMessage();
                    updateInterface();
                });
            }
        });
    }

    private void updateInterface() {
        boolean importing = uiState == PlacementState.IMPORTING;
        boolean provisional = uiState == PlacementState.PROVISIONAL;
        placementActions.setVisibility(provisional ? View.VISIBLE : View.GONE);
        confirmButton.setEnabled(canConfirm && !placementActionPending);
        removeButton.setEnabled(!placementActionPending);
        repositionButton.setVisibility(uiState == PlacementState.CONFIRMED ? View.VISIBLE : View.GONE);
        repositionButton.setEnabled(!placementActionPending);
        importButton.setVisibility(provisional ? View.GONE : View.VISIBLE);
        importButton.setEnabled(!importing && !placementActionPending);
        checkCenterOfMass.setVisibility(rendererState == PlacementState.NO_MODEL ? View.GONE : View.VISIBLE);
        checkCenterOfMass.setEnabled(!importing);

        String message = importing ? getString(R.string.ar_importing)
                : importError != null ? importError
                : trackingWarning != null ? trackingWarning
                : getString(placementMessage);
        if (!message.contentEquals(instructions.getText())) {
            instructions.setText(message);
        }
    }

    private void runPlacementAction(Runnable action) {
        if (placementActionPending) return;
        placementActionPending = true;
        importError = null;
        updateInterface();
        surfaceView.queueEvent(() -> {
            try {
                action.run();
            } finally {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    placementActionPending = false;
                    updateInterface();
                });
            }
        });
    }

    private boolean allowsModelGestures() {
        return uiState != PlacementState.NO_MODEL && uiState != PlacementState.IMPORTING;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_realidade_aumentada);

        surfaceView = findViewById(R.id.arCameraView);
        instructions = findViewById(R.id.arMessage);
        importButton = findViewById(R.id.arImportButton);
        placementActions = findViewById(R.id.arPlacementActions);
        confirmButton = findViewById(R.id.arConfirmButton);
        removeButton = findViewById(R.id.arRemoveButton);
        repositionButton = findViewById(R.id.arRepositionButton);
        confirmButton.setOnClickListener(v -> {
            if (uiState == PlacementState.PROVISIONAL && canConfirm) {
                runPlacementAction(renderer::confirmPlacement);
            }
        });
        removeButton.setOnClickListener(v -> {
            if (uiState == PlacementState.PROVISIONAL) {
                runPlacementAction(renderer::removePlacement);
            }
        });
        repositionButton.setOnClickListener(v -> {
            if (uiState == PlacementState.CONFIRMED) {
                runPlacementAction(renderer::reopenPlacement);
            }
        });
        importButton.setOnClickListener(v -> StlFilePicker.pick(this, openStl));
        importButton.setOnLongClickListener(v -> {
            StlFilePicker.showGuide(this, openStl, false);
            return true;
        });

        checkCenterOfMass = findViewById(R.id.checkBoxCenterOfMassAR);
        checkCenterOfMass.setVisibility(View.GONE);

        checkCenterOfMass.setOnCheckedChangeListener((buttonView, isChecked) -> {
            surfaceView.queueEvent(() ->
                    renderer.setShowCenterOfMass(isChecked)
            );
        });

        surfaceView.setEGLContextClientVersion(3);
        surfaceView.setPreserveEGLContextOnPause(true);

        renderer = new ArRenderer(this);
        renderer.placementListener = (state, message, warning, ready) -> runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            rendererState = state;
            placementMessage = message;
            trackingWarning = warning;
            canConfirm = ready;
            if (uiState != PlacementState.IMPORTING) {
                uiState = state;
            }
            updateInterface();
        });
        updateInterface();
        surfaceView.setRenderer(renderer);
        surfaceView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);

        toolbar = findViewById(R.id.arToolbar);
        setSupportActionBar(toolbar);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        android.view.View root = findViewById(R.id.arRoot);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });

        ScaleGestureDetector scaleDetector = new ScaleGestureDetector(this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        if (allowsModelGestures()) {
                            float factor = detector.getScaleFactor();
                            surfaceView.queueEvent(() -> renderer.scaleModel(factor));
                        }
                        return true;
                    }
                });
        scaleDetector.setQuickScaleEnabled(false);
        surfaceView.setOnTouchListener((view, event) -> {
            scaleDetector.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    touchStartX = event.getX();
                    touchStartY = event.getY();
                    moved = false;
                    multiTouch = false;
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    multiTouch = true;
                    moved = true;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (Math.hypot(event.getX() - touchStartX, event.getY() - touchStartY)
                            > ViewConfiguration.get(this).getScaledTouchSlop()) moved = true;
                    if (moved && !multiTouch && allowsModelGestures()) {
                        float horizontal = (event.getX() - lastTouchX) * 0.5f;
                        float vertical = (event.getY() - lastTouchY) * 0.5f;
                        surfaceView.queueEvent(() -> renderer.rotateModel(horizontal, vertical));
                    }
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    break;
                case MotionEvent.ACTION_UP:
                    if (!moved && !placementActionPending && uiState.allowsPlacement()) {
                        importError = null;
                        updateInterface();
                        float x = event.getX(), y = event.getY();
                        surfaceView.queueEvent(() -> renderer.onTap(x, y));
                    }
                    view.performClick();
                    break;
                case MotionEvent.ACTION_CANCEL:
                    moved = true;
                    break;
            }
            return true;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (ActivityCompat.checkSelfPermission(
                this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.CAMERA},
                    CAMERA_PERMISSION
            );
            return;
        }
        ArCoreApk.Availability availability = ArCoreApk.getInstance().checkAvailability(this);

        if (availability.isUnsupported()) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Realidade aumentada indisponível").setIcon(R.mipmap.ic_launcher)
                    .setMessage("Este dispositivo não oferece suporte aos serviços " +
                            "necessários para executar a realidade aumentada. " +
                            "Você ainda pode utilizar normalmente as ferramentas " +
                            "de visualização e cálculo de modelos 3D."
                    )
                    .setPositiveButton("Ok", (dialog, which) -> finish())
                    .setOnCancelListener(dialog -> finish()).show();
            return;
        }

        startSession();
    }

    private void startSession() {
        try {
            if (session == null) {
                ArCoreApk.InstallStatus status =
                        ArCoreApk.getInstance().requestInstall(
                                this, installRequested);

                if (status == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installRequested = false;
                    return;
                }

                session = new Session(this);
                CameraConfigFilter cameraFilter = new CameraConfigFilter(session);
                cameraFilter.setTargetFps(EnumSet.of(CameraConfig.TargetFps.TARGET_FPS_30));
                List<CameraConfig> cameraConfigs = session.getSupportedCameraConfigs(cameraFilter);
                if (!cameraConfigs.isEmpty()) session.setCameraConfig(cameraConfigs.get(0));

                Config config = new Config(session);

                config.setPlaneFindingMode(
                        Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL);

                config.setFocusMode(Config.FocusMode.AUTO);
                config.setLightEstimationMode(Config.LightEstimationMode.DISABLED);
                config.setInstantPlacementMode(Config.InstantPlacementMode.LOCAL_Y_UP);

                config.setDepthMode(
                        Config.DepthMode.DISABLED
                );

                session.configure(config);

                renderer.setSession(session);
            }

            session.resume();
            renderer.cameraFailed = false;
            surfaceView.queueEvent(renderer::onSessionResumed);
            surfaceView.onResume();

        } catch (Exception e) {
            Toast.makeText(
                    this,
                    "Não foi possível iniciar a RA: "
                            + e.getMessage(),
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    @Override
    protected void onPause() {
        if (session != null) {
            surfaceView.onPause();
            session.pause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        importer.shutdownNow();
        if (session != null) {
            session.close();
            session = null;
        }
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults);

        if (requestCode == CAMERA_PERMISSION) {
            if (grantResults.length == 0
                    || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(
                        this,
                        "A permissão da câmera é necessária para a RA.",
                        Toast.LENGTH_LONG
                ).show();
                finish();
            } else if (session == null) {
                startSession();
            }
        }
    }

    private static class ArRenderer
            implements GLSurfaceView.Renderer {

        private final RealidadeAumentada activity;
        private volatile Session session;
        private int cameraTexture = -1;
        private boolean textureSet = false;
        private int cameraProgram;
        private int objectProgram;

        private int cameraPosition;
        private int cameraTexCoord;
        private int objectPosition;
        private int objectNormal;
        private int mvLocation;
        private int mvpLocation;

        private FloatBuffer quadBuffer;
        private FloatBuffer texBuffer;
        private FloatBuffer modelBuffer;
        private FloatBuffer normalBuffer;
        private float modelScale = 1f;
        private float horizontalRotation;
        private float verticalRotation;
        private volatile boolean cameraFailed;

        interface PlacementListener {
            void onPlacementChanged(PlacementState state, int message, String warning, boolean canConfirm);
        }

        private PlacementListener placementListener;
        private PlacementState state = PlacementState.NO_MODEL;
        private int message = R.string.ar_no_model;
        private String trackingWarning;
        private boolean cameraTracking;
        private PlacementState publishedState = PlacementState.NO_MODEL;
        private int publishedMessage = R.string.ar_no_model;
        private String publishedWarning;
        private boolean publishedCanConfirm;

        private boolean canConfirmPlacement() {
            return state == PlacementState.PROVISIONAL && cameraTracking && anchor != null
                    && anchor.getTrackingState() == TrackingState.TRACKING
                    && (instantPlacementPoint == null
                    || instantPlacementPoint.getTrackingMethod()
                            == InstantPlacementPoint.TrackingMethod.FULL_TRACKING);
        }

        private void publishPlacement() {
            boolean ready = canConfirmPlacement();
            if (state == publishedState && message == publishedMessage
                    && Objects.equals(trackingWarning, publishedWarning) && ready == publishedCanConfirm) {
                return;
            }
            if (!Objects.equals(trackingWarning, publishedWarning) && trackingWarning != null) {
                android.util.Log.i("AR_TRACKING", trackingWarning);
            }
            publishedState = state;
            publishedMessage = message;
            publishedWarning = trackingWarning;
            publishedCanConfirm = ready;
            placementListener.onPlacementChanged(state, message, trackingWarning, ready);
        }

        void onSessionResumed() {
            textureSet = false;
            geometryChanged = true;
            tapPending = false;
            cameraTracking = false;
            publishPlacement();
        }

        private String trackingMessage(Camera camera) {
            if (camera.getTrackingState() == TrackingState.STOPPED)
                return "Rastreamento encerrado. Saia e abra a realidade aumentada novamente.";
            switch (camera.getTrackingFailureReason()) {
                case INSUFFICIENT_LIGHT:
                    return "Pouca luz. Aponte para uma área mais iluminada e confira se a câmera está descoberta.";
                case INSUFFICIENT_FEATURES:
                    return "Faltam detalhes visuais. Aponte para uma mesa com objetos; evite paredes lisas e reflexos.";
                case EXCESSIVE_MOTION:
                    return "Movimento rápido. Mova o celular devagar, deslocando-o um pouco para os lados.";
                case CAMERA_UNAVAILABLE:
                    return "Câmera indisponível. Feche outros aplicativos que usam a câmera.";
                case BAD_STATE:
                    return "Falha interna do rastreamento. Saia e abra a realidade aumentada novamente.";
                default:
                    return "Inicializando posição. Aponte para uma área iluminada com detalhes e mova o celular para os lados.";
            }
        }

        private int modelVertexCount;
        private Anchor anchor;
        private InstantPlacementPoint instantPlacementPoint;

        private int surfaceWidth;
        private int surfaceHeight;

        private final float[] projection = new float[16];
        private final float[] viewMatrix = new float[16];
        private final float[] model = new float[16];
        private final float[] mv = new float[16];
        private final float[] mvp = new float[16];

        private float tapX;
        private float tapY;
        private boolean tapPending;
        private volatile boolean geometryChanged = true;

        private static final float[] QUAD = {
                -1, -1,
                1, -1,
                -1,  1,
                1,  1
        };

        private static final float[] TEX = {
                0, 0, 1, 0, 0, 1, 1, 1
        };

        ArRenderer(RealidadeAumentada activity) {
            this.activity = activity;
        }

        void setSession(Session session) {
            this.session = session;
            this.textureSet = false;
            this.geometryChanged = true;
        }

        void setModel(FloatBuffer data, FloatBuffer normals, int count, float[] center) {
            clearPlacement();
            modelBuffer = data;
            normalBuffer = normals;
            modelVertexCount = count;
            centerOfMass = center;
            showCenterOfMass = false;
            modelScale = 1f;
            horizontalRotation = 0f;
            verticalRotation = 0f;
            state = PlacementState.AWAITING_PLACEMENT;
            message = R.string.ar_awaiting_placement;
            publishPlacement();
        }

        private void clearPlacement() {
            if (anchor != null) anchor.detach();
            anchor = null;
            instantPlacementPoint = null;
            tapPending = false;
        }

        void confirmPlacement() {
            tapPending = false;
            if (canConfirmPlacement()) {
                state = PlacementState.CONFIRMED;
                message = R.string.ar_confirmed;
            }
            publishPlacement();
        }

        void removePlacement() {
            if (state != PlacementState.PROVISIONAL) return;
            clearPlacement();
            state = PlacementState.AWAITING_PLACEMENT;
            message = R.string.ar_removed;
            publishPlacement();
        }

        void reopenPlacement() {
            if (state != PlacementState.CONFIRMED) return;
            tapPending = false;
            state = PlacementState.PROVISIONAL;
            message = R.string.ar_provisional;
            publishPlacement();
        }

        void scaleModel(float factor) {
            modelScale = Math.max(0.01f, Math.min(100f, modelScale * factor));
        }

        void rotateModel(float horizontal, float vertical) {
            horizontalRotation = (horizontalRotation + horizontal) % 360f;
            verticalRotation = (verticalRotation + vertical) % 360f;
        }

        void onTap(float x, float y) {
            if (activity.placementActionPending || !state.allowsPlacement()) return;
            tapX = x;
            tapY = y;
            tapPending = true;
        }

        @Override
        public void onSurfaceCreated(
                GL10 gl, EGLConfig config) {

            cameraProgram = createProgram(
                    "#version 300 es\n"
                            + "in vec2 aPosition;\n"
                            + "in vec2 aTexCoord;\n"
                            + "out vec2 vTexCoord;\n"
                            + "void main(){\n"
                            + " gl_Position=vec4(aPosition,0.0,1.0);\n"
                            + " vTexCoord=aTexCoord;\n"
                            + "}",

                    "#version 300 es\n"
                            + "#extension GL_OES_EGL_image_external_essl3 : require\n"
                            + "precision mediump float;\n"
                            + "uniform samplerExternalOES uTexture;\n"
                            + "in vec2 vTexCoord;\n"
                            + "out vec4 fragColor;\n"
                            + "void main(){fragColor=texture(uTexture,vTexCoord);}"
            );

            objectProgram = createProgram(ModelShaders.VERTEX, ModelShaders.FRAGMENT);

            cameraPosition = GLES30.glGetAttribLocation(
                    cameraProgram, "aPosition");
            cameraTexCoord = GLES30.glGetAttribLocation(
                    cameraProgram, "aTexCoord");

            objectPosition = GLES30.glGetAttribLocation(
                    objectProgram, "aPosition");
            objectNormal = GLES30.glGetAttribLocation(objectProgram, "aNormal");
            mvLocation = GLES30.glGetUniformLocation(objectProgram, "uMVMatrix");
            mvpLocation = GLES30.glGetUniformLocation(
                    objectProgram, "uMVPMatrix");

            quadBuffer = buffer(QUAD);
            texBuffer = buffer(TEX);
            createCenterSphere();



            int[] textures = new int[1];
            GLES30.glGenTextures(1, textures, 0);
            cameraTexture = textures[0];

            GLES30.glBindTexture(
                    GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    cameraTexture);

            GLES30.glTexParameteri(
                    GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    GLES30.GL_TEXTURE_MIN_FILTER,
                    GLES30.GL_LINEAR);
            GLES30.glTexParameteri(
                    GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    GLES30.GL_TEXTURE_MAG_FILTER,
                    GLES30.GL_LINEAR);

            textureSet = false;

            GLES30.glClearColor(0, 0, 0, 1);
            GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        }

        @Override
        public void onSurfaceChanged(
                GL10 gl, int width, int height) {

            GLES30.glViewport(0, 0, width, height);

            surfaceWidth = width;
            surfaceHeight = height;
            geometryChanged = true;
        }

        private float[] centerOfMass;
        private boolean showCenterOfMass = false;

        private FloatBuffer centerSphereBuffer;
        private FloatBuffer centerSphereNormalBuffer;
        private int centerSphereVertexCount;

        void setShowCenterOfMass(boolean show) {
            this.showCenterOfMass = show;
        }
        private void createCenterSphere() {
            Sphere sphere = new Sphere(1f, 16, 16);

            FloatBuffer verticesBuffer = sphere.getVertexBuffer().duplicate();
            verticesBuffer.position(0);

            float[] vertices = new float[sphere.getVertexCount() * 3];
            verticesBuffer.get(vertices);

            float[] normals = new float[vertices.length];

            for (int i = 0; i < vertices.length; i += 3) {
                float x = vertices[i];
                float y = vertices[i + 1];
                float z = vertices[i + 2];

                float length = (float) Math.sqrt(x * x + y * y + z * z);

                if (length > 0) {
                    normals[i] = x / length;
                    normals[i + 1] = y / length;
                    normals[i + 2] = z / length;
                }
            }

            centerSphereBuffer = buffer(vertices);
            centerSphereNormalBuffer = buffer(normals);
            centerSphereVertexCount = sphere.getVertexCount();
        }

        private void drawCenterOfMass() {

            if (!showCenterOfMass || centerOfMass == null ||
                    centerSphereBuffer == null) {
                return;
            }

            float[] markerModel = model.clone();

            Matrix.translateM(
                    markerModel, 0,
                    centerOfMass[0],
                    centerOfMass[1],
                    centerOfMass[2]
            );

            // Tamanho da esfera
            Matrix.scaleM(markerModel, 0, 0.025f, 0.025f, 0.025f);

            float[] markerMV = new float[16];
            float[] markerMVP = new float[16];

            Matrix.multiplyMM(markerMV, 0, viewMatrix, 0, markerModel, 0);
            Matrix.multiplyMM(markerMVP, 0, projection, 0, markerMV, 0);

            GLES30.glUseProgram(objectProgram);

            GLES30.glUniformMatrix4fv(mvpLocation, 1, false, markerMVP, 0);
            GLES30.glUniformMatrix4fv(mvLocation, 1, false, markerMV, 0);

            GLES30.glUniform3f(
                    GLES30.glGetUniformLocation(objectProgram, "uColor"),
                    1f, 0f, 0f
            );

            GLES30.glUniform1f(
                    GLES30.glGetUniformLocation(objectProgram, "uAlpha"),
                    1f
            );

            GLES30.glUniform1i(
                    GLES30.glGetUniformLocation(objectProgram, "uUseVertexColor"),
                    0
            );

            GLES30.glEnableVertexAttribArray(objectNormal);
            GLES30.glVertexAttribPointer(
                    objectNormal, 3, GLES30.GL_FLOAT,
                    false, 0, centerSphereNormalBuffer
            );

            GLES30.glEnableVertexAttribArray(objectPosition);
            GLES30.glVertexAttribPointer(
                    objectPosition, 3, GLES30.GL_FLOAT,
                    false, 0, centerSphereBuffer
            );

            GLES30.glDrawArrays(
                    GLES30.GL_TRIANGLES, 0, centerSphereVertexCount
            );

            GLES30.glDisableVertexAttribArray(objectPosition);
            GLES30.glDisableVertexAttribArray(objectNormal);
        }

        @Override
        public void onDrawFrame(GL10 gl) {
            GLES30.glClear(
                    GLES30.GL_COLOR_BUFFER_BIT |
                            GLES30.GL_DEPTH_BUFFER_BIT
            );

            Session currentSession = session;
            if (currentSession == null || cameraFailed) {
                return;
            }

            try {
                if (!textureSet && cameraTexture >= 0) {
                    currentSession.setCameraTextureName(cameraTexture);
                    textureSet = true;
                }

                if (geometryChanged && surfaceWidth > 0 && surfaceHeight > 0) {
                    currentSession.setDisplayGeometry(
                            activity.getWindowManager()
                                    .getDefaultDisplay().getRotation(),
                            surfaceWidth,
                            surfaceHeight
                    );
                    geometryChanged = false;
                }

                Frame frame = currentSession.update();
                Camera camera = frame.getCamera();



                drawCamera(frame);
                cameraTracking = camera.getTrackingState() == TrackingState.TRACKING;
                trackingWarning = cameraTracking ? null : trackingMessage(camera);

                if (tapPending) {
                    tapPending = false;
                    if (!activity.placementActionPending && state.allowsPlacement()) {
                        if (cameraTracking) {
                            placeAnchor(frame);
                        } else {
                            showMessage(trackingWarning);
                        }
                    }
                }

                publishPlacement();
                if (cameraTracking && anchor != null
                        && anchor.getTrackingState() == TrackingState.TRACKING) {
                    drawModel(frame);
                }

            } catch (CameraNotAvailableException e) {
                cameraFailed = true;
                cameraTracking = false;
                trackingWarning = "Câmera indisponível. Reinicie a realidade aumentada.";
                publishPlacement();
                android.util.Log.e("Calcula3D", "Câmera indisponível", e);
                showMessage(trackingWarning);

            } catch (Exception e) {
                cameraTracking = false;
                trackingWarning = "Falha na RA: " + e.getClass().getSimpleName() + ": " + e.getMessage();
                publishPlacement();
                android.util.Log.e("Calcula3D", "Erro durante a renderização da RA", e);
            }
        }

        private void drawCamera(Frame frame) {
            GLES30.glDisable(GLES30.GL_DEPTH_TEST);
            GLES30.glUseProgram(cameraProgram);

            quadBuffer.position(0);
            texBuffer.position(0);

            frame.transformCoordinates2d(
                    Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES,
                    quadBuffer,
                    Coordinates2d.TEXTURE_NORMALIZED,
                    texBuffer);

            GLES30.glEnableVertexAttribArray(cameraPosition);
            GLES30.glVertexAttribPointer(
                    cameraPosition, 2, GLES30.GL_FLOAT,
                    false, 0, quadBuffer);

            GLES30.glEnableVertexAttribArray(cameraTexCoord);
            GLES30.glVertexAttribPointer(
                    cameraTexCoord, 2, GLES30.GL_FLOAT,
                    false, 0, texBuffer);

            GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
            GLES30.glBindTexture(
                    GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                    cameraTexture);

            GLES30.glDrawArrays(
                    GLES30.GL_TRIANGLE_STRIP, 0, 4);

            GLES30.glDisableVertexAttribArray(cameraPosition);
            GLES30.glDisableVertexAttribArray(cameraTexCoord);

            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
            GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        }

        private void placeAnchor(Frame frame) {
            List<HitResult> hits = frame.hitTest(tapX, tapY);

            for (HitResult hit : hits) {
                if (!(hit.getTrackable() instanceof Plane)) {
                    continue;
                }

                Plane plane = (Plane) hit.getTrackable();

                if (plane.getTrackingState() == TrackingState.TRACKING
                        && plane.isPoseInPolygon(hit.getHitPose())) {

                    replaceAnchor(hit.createAnchor(), null);
                    return;
                }
            }

            List<HitResult> approximateHits = frame.hitTestInstantPlacement(tapX, tapY, 1.0f);
            for (HitResult hit : approximateHits) {
                if (hit.getTrackable() instanceof InstantPlacementPoint) {
                    InstantPlacementPoint point = (InstantPlacementPoint) hit.getTrackable();
                    if (point.getTrackingState() == TrackingState.TRACKING) {
                        replaceAnchor(hit.createAnchor(), point);
                        return;
                    }
                }
            }
            showMessage("Não foi possível posicionar neste ponto. Aponte para uma área com detalhes e toque novamente.");
        }

        private void replaceAnchor(Anchor nextAnchor, InstantPlacementPoint point) {
            boolean repositioning = anchor != null;
            if (repositioning) anchor.detach();
            anchor = nextAnchor;
            instantPlacementPoint = point;
            state = PlacementState.PROVISIONAL;
            message = repositioning ? R.string.ar_repositioned : R.string.ar_provisional;
        }

        private void showMessage(String message) {
            activity.runOnUiThread(() ->
                    Toast.makeText(
                            activity,
                            message,
                            Toast.LENGTH_SHORT
                    ).show()
            );
        }

        private void drawModel(Frame frame) {
            anchor.getPose().toMatrix(model, 0);
            Matrix.rotateM(model, 0, verticalRotation, 1, 0, 0);
            Matrix.rotateM(model, 0, horizontalRotation, 0, 1, 0);
            Matrix.scaleM(model, 0, modelScale, modelScale, modelScale);

            frame.getCamera().getViewMatrix(
                    viewMatrix, 0);

            frame.getCamera().getProjectionMatrix(
                    projection, 0, 0.01f, 100f);

            Matrix.multiplyMM(
                    mv, 0, viewMatrix, 0, model, 0);
            Matrix.multiplyMM(
                    mvp, 0, projection, 0, mv, 0);

            GLES30.glUseProgram(objectProgram);
            GLES30.glUniformMatrix4fv(
                    mvpLocation, 1, false, mvp, 0);

            GLES30.glUniformMatrix4fv(mvLocation, 1, false, mv, 0);
            // Desenha primeiro o centro de massa
            if (showCenterOfMass) {
                GLES30.glDisable(GLES30.GL_BLEND);
                GLES30.glDepthMask(true);

                drawCenterOfMass();

                // Recupera as matrizes da malha
                GLES30.glUseProgram(objectProgram);

                GLES30.glUniformMatrix4fv(
                        mvpLocation, 1, false, mvp, 0
                );

                GLES30.glUniformMatrix4fv(
                        mvLocation, 1, false, mv, 0
                );
            }

// Cor original do modelo
            GLES30.glUniform3f(
                    GLES30.glGetUniformLocation(objectProgram, "uColor"),
                    0.20f, 0.62f, 0.95f
            );

// Configura a translucidez
            if (showCenterOfMass) {
                GLES30.glUniform1f(
                        GLES30.glGetUniformLocation(objectProgram, "uAlpha"),
                        0.65f
                );

                GLES30.glEnable(GLES30.GL_BLEND);

                GLES30.glBlendFunc(
                        GLES30.GL_SRC_ALPHA,
                        GLES30.GL_ONE_MINUS_SRC_ALPHA
                );

                GLES30.glDepthMask(false);

            } else {
                GLES30.glUniform1f(
                        GLES30.glGetUniformLocation(objectProgram, "uAlpha"),
                        1f
                );

                GLES30.glDisable(GLES30.GL_BLEND);
                GLES30.glDepthMask(true);
            }

// Desenha o modelo
            GLES30.glEnableVertexAttribArray(objectNormal);

            GLES30.glVertexAttribPointer(
                    objectNormal, 3, GLES30.GL_FLOAT,
                    false, 0, normalBuffer
            );

            GLES30.glEnableVertexAttribArray(objectPosition);

            GLES30.glVertexAttribPointer(
                    objectPosition, 3, GLES30.GL_FLOAT,
                    false, 0, modelBuffer
            );

            GLES30.glDrawArrays(
                    GLES30.GL_TRIANGLES, 0, modelVertexCount
            );

// Restaura o estado
            GLES30.glDepthMask(true);
            GLES30.glDisable(GLES30.GL_BLEND);

            GLES30.glDisableVertexAttribArray(objectPosition);
            GLES30.glDisableVertexAttribArray(objectNormal);
        }

        private static FloatBuffer buffer(float[] data) {
            FloatBuffer result = ByteBuffer
                    .allocateDirect(data.length * 4)
                    .order(ByteOrder.nativeOrder())
                    .asFloatBuffer();

            result.put(data);
            result.position(0);
            return result;
        }

        private static int createProgram(
                String vertexSource, String fragmentSource) {

            int vertex = compileShader(
                    GLES30.GL_VERTEX_SHADER, vertexSource);
            int fragment = compileShader(
                    GLES30.GL_FRAGMENT_SHADER, fragmentSource);

            int program = GLES30.glCreateProgram();
            GLES30.glAttachShader(program, vertex);
            GLES30.glAttachShader(program, fragment);
            GLES30.glLinkProgram(program);

            int[] status = new int[1];
            GLES30.glGetProgramiv(
                    program, GLES30.GL_LINK_STATUS, status, 0);

            if (status[0] == 0) {
                String error = GLES30.glGetProgramInfoLog(program);
                GLES30.glDeleteProgram(program);
                throw new RuntimeException(
                        "Erro ao vincular shaders: " + error);
            }

            GLES30.glDeleteShader(vertex);
            GLES30.glDeleteShader(fragment);
            return program;
        }

        private static int compileShader(
                int type, String source) {

            int shader = GLES30.glCreateShader(type);
            GLES30.glShaderSource(shader, source);
            GLES30.glCompileShader(shader);

            int[] status = new int[1];
            GLES30.glGetShaderiv(
                    shader, GLES30.GL_COMPILE_STATUS, status, 0);

            if (status[0] == 0) {
                String error = GLES30.glGetShaderInfoLog(shader);
                GLES30.glDeleteShader(shader);
                throw new RuntimeException(
                        "Erro ao compilar shader: " + error);
            }

            return shader;
        }

    }
}

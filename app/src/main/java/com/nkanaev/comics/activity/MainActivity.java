package com.nkanaev.comics.activity;

import android.content.res.Configuration;
import android.graphics.PorterDuff;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.core.view.OnApplyWindowInsetsListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import com.google.android.material.navigation.NavigationView;
import com.google.android.material.navigation.NavigationView.OnNavigationItemSelectedListener;
import com.nkanaev.comics.BuildConfig;
import com.nkanaev.comics.Constants;
import com.nkanaev.comics.MainApplication;
import com.nkanaev.comics.R;
import com.nkanaev.comics.fragment.AboutFragment;
import com.nkanaev.comics.fragment.BrowserFragment;
import com.nkanaev.comics.fragment.LibraryFragment;
import com.nkanaev.comics.managers.LocalCoverHandler;
import com.nkanaev.comics.managers.Scanner;
import com.nkanaev.comics.managers.Utils;
import com.nkanaev.comics.view.GestureOverlayLayout;
import com.nkanaev.comics.view.NavBGImageView;
import com.squareup.picasso.Picasso;


public class MainActivity extends AppCompatActivity {
    private final static String STATE_CURRENT_MENU_ITEM = "STATE_CURRENT_MENU_ITEM";
    private final static String STATE_INITIAL_SCAN_RAN_ALREADY = "INITIAL_SCAN_FINISHED";
    public static String PACKAGE_NAME;

    private DrawerLayout mDrawerLayout;
    private ActionBarDrawerToggle mDrawerToggle;
    private int mCurrentNavItem;
    private Picasso mPicasso;

    private static boolean mInitialLibraryScanRanAlready = false;

    private final FragmentManager.OnBackStackChangedListener mBackStackListener =
            new FragmentManager.OnBackStackChangedListener() {
                @Override
                public void onBackStackChanged() {
                    updateUpButtonVisibility();
                }
            };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.setContentView(
                BuildConfig.DEBUG ? R.layout.layout_main_debug : R.layout.layout_main);
        super.onCreate(savedInstanceState);

        PACKAGE_NAME = getApplicationContext().getPackageName();

        Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        getSupportFragmentManager().addOnBackStackChangedListener(mBackStackListener);

        if (Utils.isLollipopOrLater()) {
            toolbar.setElevation(8);
        }

        // API35 forced edge-to-edge fix: apply system bar paddings
        if (Utils.isVanillaIceCreamOrLater()) {
            getWindow().getDecorView().setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @NonNull
                @Override
                public WindowInsets onApplyWindowInsets(@NonNull View v, @NonNull WindowInsets insets) {
                    android.graphics.Insets systemBarsInsets = insets.getInsets(WindowInsets.Type.systemBars());
                    v.setPadding(systemBarsInsets.left, systemBarsInsets.top, systemBarsInsets.right, systemBarsInsets.bottom);
                    return insets;
                }
            });
        }

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setHomeButtonEnabled(true);
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setDisplayShowCustomEnabled(true);
            actionBar.setDisplayShowTitleEnabled(false);
            actionBar.setCustomView(R.layout.action_bar_title_layout);
            actionBar.setTitle("");
        }

        mPicasso = new Picasso.Builder(this)
                .addRequestHandler(new LocalCoverHandler(this))
                .build();

        NavigationView navigationView = (NavigationView) findViewById(R.id.navigation_view);
        setupNavigationView(navigationView);
        // API35 edge-to-edge fix: remove bottom padding in navmenu
        if (Utils.isVanillaIceCreamOrLater()) {
            ViewCompat.setOnApplyWindowInsetsListener(
                    navigationView,
                    new OnApplyWindowInsetsListener() {
                        @NonNull
                        @Override
                        public WindowInsetsCompat onApplyWindowInsets(@NonNull View view, @NonNull WindowInsetsCompat insets) {
                            // apply to frame to position scrollbar properly
                            view.setPadding(0, 0, 0, 0);
                            return WindowInsetsCompat.CONSUMED;
                        }
                    }
            );
        }

        mDrawerLayout = (DrawerLayout) findViewById(R.id.drawer_layout);
        // reset nav drawer bg, lock/unlock for gesture navigation
        mDrawerToggle = new ActionBarDrawerToggle(
                this, mDrawerLayout,
                R.string.drawer_open, R.string.drawer_close) {
            @Override
            public void onDrawerClosed(View drawerView) {
                if (isGestureNavEnabled(drawerView))
                    mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);

                NavBGImageView navBG = mDrawerLayout.findViewById(R.id.drawer_bg_image);
                if (navBG != null) navBG.reset();

                super.onDrawerClosed(drawerView);
            }

            @Override
            public void onDrawerOpened(View drawerView) {
                if (isGestureNavEnabled(drawerView))
                    mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED);

                super.onDrawerOpened(drawerView);
            }
        };
        mDrawerLayout.setDrawerListener(mDrawerToggle);

        // initially disable drawer swipe out only when gesture navigation is active
        ViewCompat.setOnApplyWindowInsetsListener(mDrawerLayout, new OnApplyWindowInsetsListener() {
            @Override
            public WindowInsetsCompat onApplyWindowInsets(@NonNull View v, @NonNull WindowInsetsCompat insets) {
                if (isGestureNavEnabled(v) && !mDrawerLayout.isDrawerOpen(GravityCompat.START))
                    mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
                else
                    mDrawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED);

                return insets;
            }
        });

        // prevent rescan when view is rotated or activity just restarted
        if (savedInstanceState != null)
            mInitialLibraryScanRanAlready = savedInstanceState.getBoolean(STATE_INITIAL_SCAN_RAN_ALREADY);
        // initial library refresh
        if (!mInitialLibraryScanRanAlready) {
            Utils.cleanCacheDir();
            Scanner.getInstance().scanLibrary();
            mInitialLibraryScanRanAlready = true;
        }

        if (savedInstanceState == null) {
            setFragment(new LibraryFragment());
            mCurrentNavItem = R.id.drawer_menu_library;
            navigationView.getMenu().findItem(mCurrentNavItem).setChecked(true);
        } else {
            mCurrentNavItem = savedInstanceState.getInt(STATE_CURRENT_MENU_ITEM);
            navigationView.getMenu().findItem(mCurrentNavItem).setChecked(true);
        }
        // ensure indicator is shown properly
        updateUpButtonVisibility();

        // handle back button, back gesture navigation
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                navigateUp();
            }
        });

        // activate show gestures switch (in debug builds only)
        GestureOverlayLayout g = findViewById(R.id.gesture_layout);
        if (g != null) {
            // restore state
            boolean onOff = MainApplication.getPreferences().
                    getBoolean(Constants.SETTINGS_DEBUG_GESTURES, false);
            g.setGestureVisible(onOff);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        getSupportFragmentManager().removeOnBackStackChangedListener(mBackStackListener);
    }

    public Toolbar getToolbar() {
        return findViewById(R.id.toolbar);
    }

    @Override
    public void setTitle(CharSequence title) {
        TextView titleView = findViewById(R.id.action_bar_title);
        if (titleView != null)
            titleView.setText(title);
        else
            getSupportActionBar().setTitle(title);
    }

    public void setSubTitle(CharSequence title) {
        TextView subtitle = (TextView) findViewById(R.id.action_bar_subtitle);
        if (subtitle == null) {
            getSupportActionBar().setSubtitle(title);
            return;
        }

        if (title == null || title.toString().isEmpty()) {
            subtitle.setVisibility(View.GONE);
            title = "";
        } else {
            subtitle.setVisibility(View.VISIBLE);
        }
        subtitle.setText(title);
    }

    @Override
    protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        mDrawerToggle.syncState();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putInt(STATE_CURRENT_MENU_ITEM, mCurrentNavItem);
        outState.putBoolean(STATE_INITIAL_SCAN_RAN_ALREADY, mInitialLibraryScanRanAlready);
        super.onSaveInstanceState(outState);
        Log.d("Bundle_Activity", outState.toString());
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        mDrawerToggle.onConfigurationChanged(newConfig);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        // customize search item if set in menu
        MenuItem searchItem = menu.findItem(R.id.search);
        if (searchItem != null) {
            // fix software keyboard fills screen in landscape
            SearchView search = (SearchView) searchItem.getActionView();
            int options = search.getImeOptions();
            search.setImeOptions(options | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            // fix icon appearance
            ImageView icon = search.findViewById(androidx.appcompat.R.id.search_button);
            if (icon != null) {
                // color icon white, remove greyish tint
                icon.setColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN);
                // replace icon if wanted
                //icon.setImageDrawable(getResources().getDrawable(R.drawable.ic_search_white_24dp));
            }
        }

        return super.onPrepareOptionsMenu(menu);
    }

    public Picasso getPicasso() {
        return mPicasso;
    }

    private void setFragment(Fragment fragment) {
        FragmentManager fragmentManager = getSupportFragmentManager();
        if (fragmentManager.getBackStackEntryCount() >= 1) {
            fragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE);
        }

        fragmentManager
                .beginTransaction()
                .replace(R.id.content_frame, fragment)
                .commit();
    }

    public void pushFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content_frame, fragment)
                .addToBackStack(null)
                .commit();
    }

    private boolean popFragment() {
        FragmentManager fragmentManager = getSupportFragmentManager();
        int count = fragmentManager.getBackStackEntryCount();
        if (count > 0) {
            fragmentManager.popBackStack();
            return true;
        }
        return false;
    }

    private void setupNavigationView(NavigationView view) {
        view.setNavigationItemSelectedListener(new OnNavigationItemSelectedListener() {
            @Override
            public boolean onNavigationItemSelected(MenuItem menuItem) {
                if (mCurrentNavItem == menuItem.getItemId()) {
                    mDrawerLayout.closeDrawers();
                    return true;
                }

                final int selectedItem = menuItem.getItemId();
                if (selectedItem == R.id.drawer_menu_library)
                    setFragment(new LibraryFragment());
                else if (selectedItem == R.id.drawer_menu_browser)
                    setFragment(new BrowserFragment());
                else if (selectedItem == R.id.drawer_menu_about)
                    setFragment(new AboutFragment());

                mCurrentNavItem = menuItem.getItemId();
                menuItem.setChecked(true);
                mDrawerLayout.closeDrawers();
                return true;
            }
        });
    }

    @Override
    public boolean onSupportNavigateUp() {
        if (!popFragment()) {
            if (mDrawerLayout.isDrawerOpen(GravityCompat.START))
                mDrawerLayout.closeDrawers();
            else
                mDrawerLayout.openDrawer(GravityCompat.START);
        }
        return super.onSupportNavigateUp();
    }

    private void navigateUp() {
        if (mDrawerLayout.isDrawerOpen(GravityCompat.START)) {
            mDrawerLayout.closeDrawers();
            return;
        }

        if (!popFragment()) {
            finish();
        }
    }

    private void updateUpButtonVisibility() {
        int backStackCount = getSupportFragmentManager().getBackStackEntryCount();
        boolean canGoBack = backStackCount > 0;

        if (getSupportActionBar() != null) {
            mDrawerToggle.setDrawerIndicatorEnabled(!canGoBack);
        }
    }

    private static boolean isGestureNavEnabled(View v) {
        Insets gestureInsets = ViewCompat.getRootWindowInsets(v).getInsets(WindowInsetsCompat.Type.systemGestures());
        // we really only need left side for the nav drawer
        return gestureInsets.left > 0 /*|| gestureInsets.right > 0*/;
    }
}

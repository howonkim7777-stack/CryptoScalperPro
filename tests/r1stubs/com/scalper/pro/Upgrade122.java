package com.scalper.pro;
import android.content.SharedPreferences;
import org.json.JSONObject;
final class Upgrade122 { static JSONObject state(SharedPreferences p){return new JSONObject(p.getString("state","{}"));} }

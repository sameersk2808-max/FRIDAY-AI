package com.friday.ai;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Permission-gated live weather and one-shot location commands. */
public final class FridayLiveInfo {
 private static final int WEATHER_PERMISSION=782, LOCATION_PERMISSION=783;
 private static final ExecutorService NET=Executors.newSingleThreadExecutor();
 private static MainActivity pendingActivity;
 private static Consumer<String> pendingReply;
 private static boolean pendingWeather;
 private FridayLiveInfo(){}

 public static boolean route(MainActivity a,String raw,Consumer<String> reply){
  if(raw==null)return false;
  String q=raw.trim();
  Matcher m=Pattern.compile("(?i)^(?:weather|forecast|temperature)(?:\\s+(?:in|for|at)\\s+(.+))?$").matcher(q);
  if(m.matches()){
   String place=m.group(1)==null?"":m.group(1).trim();
   if(!place.isEmpty()){fetchCityWeather(place,reply);return true;}
   requestLocation(a,true,reply);return true;
  }
  if(q.matches("(?i)^(?:where am i|my location|current location|share my location|show my location|live location)$")){
   requestLocation(a,false,reply);return true;
  }
  return false;
 }

 private static void requestLocation(MainActivity a,boolean weather,Consumer<String> reply){
  if(Build.VERSION.SDK_INT>=23 && a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED &&
    a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
   pendingActivity=a;pendingReply=reply;pendingWeather=weather;
   a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},weather?WEATHER_PERMISSION:LOCATION_PERMISSION);
   reply.accept("Allow location access while using FRIDAY. No location is shared with anyone.");
   return;
  }
  locate(a,weather,reply);
 }

 public static void onPermissionResult(MainActivity a,int requestCode,int[] grants){
  if(requestCode!=WEATHER_PERMISSION&&requestCode!=LOCATION_PERMISSION)return;
  Consumer<String> cb=pendingReply==null?a::reply:pendingReply;
  boolean weather=requestCode==WEATHER_PERMISSION;
  pendingReply=null;pendingActivity=null;
  boolean ok=false;for(int g:grants)if(g==PackageManager.PERMISSION_GRANTED)ok=true;
  if(ok)locate(a,weather,cb);else cb.accept("Location permission denied. I cannot determine your current location.");
 }

 @SuppressWarnings("MissingPermission")
 private static void locate(MainActivity a,boolean weather,Consumer<String> reply){
  try{
   LocationManager lm=(LocationManager)a.getSystemService(Context.LOCATION_SERVICE);
   Location best=null;
   for(String provider:lm.getProviders(true)){
    Location candidate=lm.getLastKnownLocation(provider);
    if(candidate!=null&&(best==null||candidate.getTime()>best.getTime()))best=candidate;
   }
   if(best!=null&&System.currentTimeMillis()-best.getTime()<15*60*1000L){handleLocation(a,best,weather,reply);return;}
   final Handler h=new Handler(Looper.getMainLooper());
   final boolean[] finished={false};
   LocationListener listener=new LocationListener(){
    public void onLocationChanged(Location l){if(finished[0])return;finished[0]=true;try{lm.removeUpdates(this);}catch(Exception ignored){}handleLocation(a,l,weather,reply);}
    public void onProviderEnabled(String p){}
    public void onProviderDisabled(String p){}
    public void onStatusChanged(String p,int s,Bundle b){}
   };
   String provider=lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)?LocationManager.NETWORK_PROVIDER:LocationManager.GPS_PROVIDER;
   lm.requestSingleUpdate(provider,listener,Looper.getMainLooper());
   h.postDelayed(()->{if(!finished[0]){finished[0]=true;try{lm.removeUpdates(listener);}catch(Exception ignored){}reply.accept("Could not get a fresh location. Turn on device Location and try again.");}},12000);
  }catch(Exception e){reply.accept("Location unavailable. Check Android Location settings and permission.");}
 }

 private static void handleLocation(MainActivity a,Location l,boolean weather,Consumer<String> reply){
  double lat=l.getLatitude(),lon=l.getLongitude();
  if(weather){fetchWeather(lat,lon,"your current area",reply);return;}
  String url="https://www.google.com/maps/search/?api=1&query="+lat+","+lon;
  try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));reply.accept("Current location opened in Maps. Review it before sharing it with anyone.");}
  catch(Exception e){reply.accept("Could not open Maps with the current location.");}
 }

 private static void fetchCityWeather(String place,Consumer<String> reply){
  NET.execute(()->{
   try{
    String geo=http("https://geocoding-api.open-meteo.com/v1/search?name="+Uri.encode(place)+"&count=1&language=en&format=json");
    org.json.JSONArray results=new org.json.JSONObject(geo).optJSONArray("results");
    if(results==null||results.length()==0){reply.accept("I couldn't find that place for weather.");return;}
    org.json.JSONObject p=results.getJSONObject(0);
    fetchWeather(p.getDouble("latitude"),p.getDouble("longitude"),p.optString("name",place),reply);
   }catch(Exception e){reply.accept("Live weather lookup failed. Check internet and try again.");}
  });
 }
 private static void fetchWeather(double lat,double lon,String label,Consumer<String> reply){
  NET.execute(()->{
   try{
    String json=http("https://api.open-meteo.com/v1/forecast?latitude="+lat+"&longitude="+lon+"&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,wind_speed_10m&timezone=auto");
    org.json.JSONObject current=new org.json.JSONObject(json).getJSONObject("current");
    double temp=current.optDouble("temperature_2m",Double.NaN),feels=current.optDouble("apparent_temperature",Double.NaN);
    int code=current.optInt("weather_code",-1);
    String result="Live weather for "+label+" (Open-Meteo)\n"+weatherText(code)+"\nTemperature: "+Math.round(temp)+"°C; feels like "+Math.round(feels)+"°C\nHumidity: "+current.optInt("relative_humidity_2m")+"%\nWind: "+current.optDouble("wind_speed_10m")+" km/h\nUpdated: "+current.optString("time");
    new Handler(Looper.getMainLooper()).post(()->reply.accept(result));
   }catch(Exception e){new Handler(Looper.getMainLooper()).post(()->reply.accept("Live weather service unavailable. Check internet and try again."));}
  });
 }
 private static String http(String address)throws Exception{
  HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();c.setConnectTimeout(9000);c.setReadTimeout(9000);c.setRequestMethod("GET");
  try{int status=c.getResponseCode();if(status<200||status>=300)throw new Exception("HTTP "+status);BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream()));StringBuilder b=new StringBuilder();String line;while((line=r.readLine())!=null)b.append(line);r.close();return b.toString();}finally{c.disconnect();}
 }
 private static String weatherText(int c){
  if(c==0)return "Clear sky";if(c<=3&&c>=1)return "Partly cloudy";
  if(c==45||c==48)return "Fog";if(c>=51&&c<=57)return "Drizzle";
  if(c>=61&&c<=67)return "Rain";if(c>=71&&c<=77)return "Snow";
  if(c>=80&&c<=82)return "Rain showers";if(c>=85&&c<=86)return "Snow showers";
  if(c>=95)return "Thunderstorm";return "Conditions unavailable";
 }
}

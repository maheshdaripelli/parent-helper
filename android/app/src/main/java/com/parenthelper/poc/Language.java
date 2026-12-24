package com.parenthelper.poc;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Per-phone app language; independent of the user's device enrollment. */
final class Language {
    private static final Map<String,String> TELUGU=new HashMap<>();
    static {
        TELUGU.put("Help your family, wherever you are.", "మీరు ఎక్కడ ఉన్నా మీ కుటుంబానికి సహాయం చేయండి.");
        TELUGU.put("Language • భాష", "భాష • Language");
        TELUGU.put("Choose your language", "మీ భాషను ఎంచుకోండి");
        TELUGU.put("You can change this later.", "మీరు దీన్ని తర్వాత మార్చుకోవచ్చు.");
        TELUGU.put("End the current help session first.", "ముందుగా ప్రస్తుత సహాయ సెషన్‌ను ముగించండి.");
        TELUGU.put("Could not complete the request. Try again.", "అభ్యర్థన పూర్తి కాలేదు. మళ్లీ ప్రయత్నించండి.");
        TELUGU.put("Could not enable notifications. Try again.", "నోటిఫికేషన్లు ఆన్ కాలేదు. మళ్లీ ప్రయత్నించండి.");
        TELUGU.put("Loading family devices…", "కుటుంబ ఫోన్లు లోడ్ అవుతున్నాయి…");
        TELUGU.put("Waiting for your family member to allow help…", "మీ కుటుంబ సభ్యుడి అనుమతి కోసం వేచి ఉన్నాం…");
        TELUGU.put("Please wait…", "దయచేసి వేచి ఉండండి…");
        TELUGU.put("Family notifications aren't configured", "కుటుంబ నోటిఫికేషన్లు సిద్ధంగా లేవు");
        TELUGU.put("The Firebase project must be connected before this build can receive family requests.", "కుటుంబ సహాయ అభ్యర్థనలు రావడానికి Firebase అనుసంధానం అవసరం.");
        TELUGU.put("Use one-time help instead", "ఒక్కసారి సహాయం పొందండి");
        TELUGU.put("Set up this phone once", "ఈ ఫోన్‌ను ఒక్కసారి సెటప్ చేయండి");
        TELUGU.put("Name, e.g. Father or Mahesh", "పేరు, ఉదా: నాన్న లేదా మహేష్");
        TELUGU.put("This phone needs help", "ఈ ఫోన్‌కు సహాయం కావాలి");
        TELUGU.put("I help my family", "నా కుటుంబానికి సహాయం చేస్తాను");
        TELUGU.put("Refresh", "మళ్లీ చూడండి");
        TELUGU.put("Hello, %s", "నమస్కారం, %s");
        TELUGU.put("%s wants to help you", "%s మీకు సహాయం చేయాలనుకుంటున్నారు");
        TELUGU.put("Allow a 20-minute help session? Nothing is shared until you choose to share photos or your screen.", "20 నిమిషాల సహాయానికి అనుమతి ఇవ్వాలా? మీరు ఫోటోలు లేదా స్క్రీన్‌ను పంచుకునే వరకు ఏదీ షేర్ కాదు.");
        TELUGU.put("✓  Allow help", "✓  సహాయానికి అనుమతి");
        TELUGU.put("Opening your help session…", "సహాయం ప్రారంభమవుతోంది…");
        TELUGU.put("Decline", "వద్దు");
        TELUGU.put("Request declined.", "అభ్యర్థన తిరస్కరించబడింది.");
        TELUGU.put("Your trusted helpers", "మీ నమ్మకమైన సహాయకులు");
        TELUGU.put("One-time pairing code", "ఒక్కసారి జత చేసే కోడ్");
        TELUGU.put("%s wants to become your trusted helper.", "%s మీ నమ్మకమైన సహాయకుడిగా ఉండాలనుకుంటున్నారు.");
        TELUGU.put("Confirm trusted helper", "నమ్మకమైన సహాయకుడిని నిర్ధారించండి");
        TELUGU.put("Trust %s?", "%s ను నమ్ముతున్నారా?");
        TELUGU.put("Confirm only the person you gave this code to. This allows them to request help, never to share your screen or photos without permission.", "మీరు కోడ్ ఇచ్చిన వ్యక్తిని మాత్రమే నిర్ధారించండి. వారు సహాయం కోరగలరు, కానీ మీ అనుమతి లేకుండా స్క్రీన్ లేదా ఫోటోలు షేర్ చేయలేరు.");
        TELUGU.put("Cancel", "రద్దు");
        TELUGU.put("Confirm", "నిర్ధారించండి");
        TELUGU.put("Family member paired.", "కుటుంబ సభ్యుడి ఫోన్ జత చేయబడింది.");
        TELUGU.put("Give this code to your helper privately. It expires after five minutes.", "ఈ కోడ్‌ను మీ సహాయకుడికి మాత్రమే చెప్పండి. ఇది ఐదు నిమిషాల్లో ముగుస్తుంది.");
        TELUGU.put("Add trusted helper", "నమ్మకమైన సహాయకుడిని జోడించండి");
        TELUGU.put("Replace pairing code", "కొత్త జత చేసే కోడ్");
        TELUGU.put("Pair your helper once.", "మీ సహాయకుడిని ఒక్కసారి జత చేయండి.");
        TELUGU.put("Notifications ready", "నోటిఫికేషన్లు సిద్ధంగా ఉన్నాయి");
        TELUGU.put("Enable help notifications", "సహాయ నోటిఫికేషన్లను ఆన్ చేయండి");
        TELUGU.put("Enable notifications", "నోటిఫికేషన్లు ఆన్ చేయండి");
        TELUGU.put("My family devices", "నా కుటుంబ ఫోన్లు");
        TELUGU.put("Waiting for approval", "అనుమతి కోసం వేచి ఉన్నాం");
        TELUGU.put("Your family member can approve from their help notification.", "మీ కుటుంబ సభ్యుడు సహాయ నోటిఫికేషన్ ద్వారా అనుమతించవచ్చు.");
        TELUGU.put("Cancel request", "అభ్యర్థన రద్దు");
        TELUGU.put("Cancelling…", "రద్దు చేస్తున్నాం…");
        TELUGU.put("Request cancelled.", "అభ్యర్థన రద్దయింది.");
        TELUGU.put("Add family device", "కుటుంబ ఫోన్ జోడించండి");
        TELUGU.put("Only needed once per phone.", "ఒక్కో ఫోన్‌కు ఒక్కసారి చాలు.");
        TELUGU.put("Pair device", "ఫోన్ జత చేయండి");
        TELUGU.put("Ask your family member to confirm this pairing on their phone.", "వారి ఫోన్‌లో జత చేయడాన్ని నిర్ధారించమని మీ కుటుంబ సభ్యుడిని అడగండి.");
        TELUGU.put("Paired devices can send help requests only. No unattended access or automatic sharing.", "జత చేసిన ఫోన్లు సహాయ అభ్యర్థనలు మాత్రమే పంపగలవు. అనుమతి లేకుండా ప్రవేశం లేదా ఆటోమేటిక్ షేరింగ్ లేదు.");
        TELUGU.put("No paired devices yet.", "ఇంకా ఫోన్లు జత కాలేదు.");
        TELUGU.put("Paired • help requests only", "జత అయింది • సహాయ అభ్యర్థనలు మాత్రమే");
        TELUGU.put("Request help session", "సహాయ అభ్యర్థన పంపండి");
        TELUGU.put("Sending a request to %s…", "%s కు అభ్యర్థన పంపుతున్నాం…");
        TELUGU.put("Request sent. Waiting for %s.", "అభ్యర్థన పంపాం. %s కోసం వేచి ఉన్నాం.");
        TELUGU.put("Remove %s", "%s ను తొలగించండి");
        TELUGU.put("Remove %s?", "%s ను తొలగించాలా?");
        TELUGU.put("This prevents future help requests until you pair again.", "మళ్లీ జత చేసే వరకు సహాయ అభ్యర్థనలు రావు.");
        TELUGU.put("Remove", "తొలగించండి");
        TELUGU.put("Pairing removed.", "జత తొలగించబడింది.");
        TELUGU.put("Enter a name (1–32 characters).", "పేరు నమోదు చేయండి (1–32 అక్షరాలు).");
        TELUGU.put("Setting up this phone…", "ఈ ఫోన్‌ను సెటప్ చేస్తున్నాం…");
        TELUGU.put("Phone set up. Pair your family once.", "ఫోన్ సిద్ధంగా ఉంది. కుటుంబ ఫోన్లను ఒక్కసారి జత చేయండి.");
        TELUGU.put("Invalid session response.", "సెషన్ స్పందన సరైనది కాదు.");
        TELUGU.put("Return to ParentHelper to start a new request.", "కొత్త అభ్యర్థన కోసం ParentHelper తెరవండి.");
        TELUGU.put("Help request declined. You can send another request.", "సహాయ అభ్యర్థన తిరస్కరించబడింది. మరో అభ్యర్థన పంపవచ్చు.");
        TELUGU.put("Help request expired. You can send another request.", "సహాయ అభ్యర్థన గడువు ముగిసింది. మరో అభ్యర్థన పంపవచ్చు.");
        TELUGU.put("Help request ended. You can send another request.", "సహాయ అభ్యర్థన ముగిసింది. మరో అభ్యర్థన పంపవచ్చు.");
        TELUGU.put("Ready", "సిద్ధం");
        TELUGU.put("Choose how you want to use ParentHelper.", "ParentHelper ను ఎలా ఉపయోగించాలో ఎంచుకోండి.");
        TELUGU.put("What would you like to do?", "మీరు ఏమి చేయాలనుకుంటున్నారు?");
        TELUGU.put("I need help", "నాకు సహాయం కావాలి");
        TELUGU.put("I'm helping someone", "నేను సహాయం చేస్తున్నాను");
        TELUGU.put("Enter help code", "సహాయ కోడ్ నమోదు చేయండి");
        TELUGU.put("Get help code", "సహాయ కోడ్ పొందండి");
        TELUGU.put("Your private help code", "మీ వ్యక్తిగత సహాయ కోడ్");
        TELUGU.put("Give this code only to the person you trust. It expires in 5 minutes.", "మీరు నమ్మే వ్యక్తికి మాత్రమే ఈ కోడ్ ఇవ్వండి. ఐదు నిమిషాల్లో గడువు ముగుస్తుంది.");
        TELUGU.put("Copy help code", "సహాయ కోడ్ కాపీ చేయండి");
        TELUGU.put("Allow assistance for 20 minutes", "20 నిమిషాల సహాయానికి అనుమతి");
        TELUGU.put("You are in control", "మీ అనుమతితోనే సహాయం");
        TELUGU.put("Your helper can only see photos you choose and a screen you explicitly share.", "మీరు ఎంచుకున్న ఫోటోలు, మీరు అనుమతించిన స్క్రీన్ మాత్రమే సహాయకుడు చూడగలరు.");
        TELUGU.put("Choose and send photos", "ఫోటోలు ఎంచుకుని పంపండి");
        TELUGU.put("Share my screen", "నా స్క్రీన్ షేర్ చేయండి");
        TELUGU.put("Stop screen sharing", "స్క్రీన్ షేరింగ్ ఆపండి");
        TELUGU.put("Your approved help session", "మీరు అనుమతించిన సహాయం");
        TELUGU.put("Ask your parent to choose photos or start screen sharing. You can view and save what they send.", "ఫోటోలు ఎంచుకోమని లేదా స్క్రీన్ షేర్ చేయమని మీ కుటుంబ సభ్యుడిని అడగండి. వారు పంపినవి చూడవచ్చు, సేవ్ చేసుకోవచ్చు.");
        TELUGU.put("Live screen • view only", "లైవ్ స్క్రీన్ • చూడటం మాత్రమే");
        TELUGU.put("Waiting for screen sharing to start.", "స్క్రీన్ షేరింగ్ కోసం వేచి ఉన్నాం.");
        TELUGU.put("Photos shared with you", "మీకు పంపిన ఫోటోలు");
        TELUGU.put("No photos yet", "ఇంకా ఫోటోలు లేవు");
        TELUGU.put("Previous", "మునుపటి");
        TELUGU.put("Next", "తర్వాతి");
        TELUGU.put("Save photo", "ఫోటో సేవ్ చేయండి");
        TELUGU.put("Share via WhatsApp or other apps", "WhatsApp లేదా ఇతర యాప్‌ల ద్వారా పంపండి");
        TELUGU.put("Clear received photos", "వచ్చిన ఫోటోలు తొలగించండి");
        TELUGU.put("End help session", "సహాయం ముగించండి");
        TELUGU.put("No remote touch control. No background access. Screen sharing is view-only and stops on screen lock or session end.", "దూరం నుంచి ఫోన్‌ను నియంత్రించలేరు. బ్యాక్‌గ్రౌండ్ ప్రవేశం లేదు. స్క్రీన్ చూడటం మాత్రమే సాధ్యం; ఫోన్ లాక్ అయినా లేదా సెషన్ ముగిసినా షేరింగ్ ఆగుతుంది.");
        TELUGU.put("Choose a new help session.", "కొత్త సహాయ సెషన్ ఎంచుకోండి.");
        TELUGU.put("ParentHelper help code", "ParentHelper సహాయ కోడ్");
        TELUGU.put("Help code copied. Share it privately.", "సహాయ కోడ్ కాపీ అయింది. నమ్మకమైన వ్యక్తితో మాత్రమే పంచుకోండి.");
        TELUGU.put("Allow your helper?", "మీ సహాయకుడికి అనుమతి ఇవ్వాలా?");
        TELUGU.put("Only approve if you know the person who entered your code. This session lasts up to 20 minutes. Nothing is shared until you choose it.", "మీ కోడ్ నమోదు చేసిన వ్యక్తి మీకు తెలిసిన వారైతేనే అనుమతించండి. సహాయం గరిష్ఠంగా 20 నిమిషాలు. మీరు ఎంచుకునే వరకు ఏదీ షేర్ కాదు.");
        TELUGU.put("Allow", "అనుమతి ఇవ్వండి");
        TELUGU.put("Approving help session…", "సహాయానికి అనుమతి ఇస్తున్నాం…");
        TELUGU.put("Session is no longer available.", "సహాయ సెషన్ ఇక అందుబాటులో లేదు.");
        TELUGU.put("You ended the help session.", "మీరు సహాయం ముగించారు.");
        TELUGU.put("Enter the 12-character help code.", "12 అక్షరాల సహాయ కోడ్ నమోదు చేయండి.");
        TELUGU.put("Connecting to ParentHelper. The free relay may take a moment to wake.", "ParentHelper కు కనెక్ట్ అవుతున్నాం. కొంత సమయం పట్టవచ్చు.");
        TELUGU.put("No photo picker is available.", "ఫోటోలు ఎంచుకునే సదుపాయం అందుబాటులో లేదు.");
        TELUGU.put("Sending selected photos…", "ఎంచుకున్న ఫోటోలు పంపుతున్నాం…");
        TELUGU.put("Queued %d selected photo(s). Ask your helper to confirm receipt.", "%d ఫోటోలు పంపడానికి సిద్ధం చేశాం. అందాయో లేదో సహాయకుడిని అడగండి.");
        TELUGU.put("Queued %d of %d. Try again if needed.", "%d / %d ఫోటోలు పంపడానికి సిద్ధం చేశాం. అవసరమైతే మళ్లీ ప్రయత్నించండి.");
        TELUGU.put("Allow notifications, then tap Share my screen again.", "నోటిఫికేషన్లకు అనుమతి ఇచ్చి, మళ్లీ స్క్రీన్ షేర్ చేయండి.");
        TELUGU.put("Enable ParentHelper notifications before screen sharing.", "స్క్రీన్ షేర్ చేయడానికి ముందు ParentHelper నోటిఫికేషన్లు ఆన్ చేయండి.");
        TELUGU.put("Start live screen sharing?", "లైవ్ స్క్రీన్ షేరింగ్ ప్రారంభించాలా?");
        TELUGU.put("Your helper can see the screen you select. Close private apps first. You can stop at any time; no remote touches are allowed.", "మీరు ఎంచుకున్న స్క్రీన్‌ను సహాయకుడు చూడగలరు. ముందుగా వ్యక్తిగత యాప్‌లు మూసేయండి. ఎప్పుడైనా ఆపవచ్చు; దూరం నుంచి ఫోన్‌ను నియంత్రించలేరు.");
        TELUGU.put("Continue", "కొనసాగించండి");
        TELUGU.put("Screen sharing is unavailable.", "స్క్రీన్ షేరింగ్ అందుబాటులో లేదు.");
        TELUGU.put("Send selected photos?", "ఎంచుకున్న ఫోటోలు పంపాలా?");
        TELUGU.put("Send %d selected photo(s) to the helper in this approved session.", "ఈ అనుమతించిన సహాయ సెషన్‌లో సహాయకుడికి %d ఫోటోలు పంపండి.");
        TELUGU.put("Send", "పంపండి");
        TELUGU.put("Could not start screen sharing. Try again.", "స్క్రీన్ షేరింగ్ ప్రారంభం కాలేదు. మళ్లీ ప్రయత్నించండి.");
        TELUGU.put("Photo saved.", "ఫోటో సేవ్ అయింది.");
        TELUGU.put("Could not save photo.", "ఫోటో సేవ్ కాలేదు.");
        TELUGU.put("Photo %d of %d", "ఫోటో %d / %d");
        TELUGU.put("No photo-saving app available.", "ఫోటో సేవ్ చేసే యాప్ అందుబాటులో లేదు.");
        TELUGU.put("Shared photo", "పంచుకున్న ఫోటో");
        TELUGU.put("Share received photo", "అందిన ఫోటో పంపండి");
        TELUGU.put("Could not share photo.", "ఫోటో పంపలేకపోయాం.");
        TELUGU.put("Help connected", "సహాయం కనెక్ట్ అయింది");
        TELUGU.put("Waiting for helper", "సహాయకుడి కోసం వేచి ఉన్నాం");
        TELUGU.put("Connecting", "కనెక్ట్ అవుతోంది");
        TELUGU.put("Session limit: 20 minutes • end anytime", "సహాయం 20 నిమిషాలు • ఎప్పుడైనా ముగించవచ్చు");
        TELUGU.put("Join help session", "సహాయ సెషన్‌లో చేరండి");
        TELUGU.put("Family help requests", "కుటుంబ సహాయ అభ్యర్థనలు");
        TELUGU.put("Requests from people you paired with. Nothing is shared until you choose it.", "మీరు జత చేసిన వ్యక్తుల అభ్యర్థనలు. మీ అనుమతి లేకుండా ఏదీ షేర్ కాదు.");
        TELUGU.put("Family help request", "కుటుంబ సహాయ అభ్యర్థన");
        TELUGU.put("Tap to review a request from your paired helper.", "మీ సహాయకుడి అభ్యర్థన చూడటానికి ఇక్కడ నొక్కండి.");
        TELUGU.put("Review request", "అభ్యర్థన చూడండి");
        TELUGU.put("Live screen assistance", "లైవ్ స్క్రీన్ సహాయం");
        TELUGU.put("Displays live screen sharing and an immediate stop action.", "స్క్రీన్ షేరింగ్ మరియు వెంటనే ఆపే బటన్ చూపిస్తుంది.");
        TELUGU.put("ParentHelper: screen sharing", "ParentHelper: స్క్రీన్ షేరింగ్");
        TELUGU.put("Your approved helper can view the shared screen.", "మీరు అనుమతించిన సహాయకుడు షేర్ చేసిన స్క్రీన్‌ను చూడగలరు.");
        TELUGU.put("Stop sharing", "షేరింగ్ ఆపండి");
        TELUGU.put("Check the one-time help code, or create a fresh session.", "సహాయ కోడ్ సరిచూడండి లేదా కొత్త సెషన్ ప్రారంభించండి.");
        TELUGU.put("Could not connect. Check your internet connection and try again.", "కనెక్ట్ కాలేదు. ఇంటర్నెట్ సరిచూసి మళ్లీ ప్రయత్నించండి.");
        TELUGU.put("Could not open the approved family session.", "అనుమతించిన కుటుంబ సెషన్ తెరవలేకపోయాం.");
        TELUGU.put("Waiting for your trusted helper to connect.", "మీ నమ్మకమైన సహాయకుడు కనెక్ట్ అయ్యే వరకు వేచి ఉన్నాం.");
        TELUGU.put("Give the help code to the person you trust.", "మీరు నమ్మే వ్యక్తికి సహాయ కోడ్ ఇవ్వండి.");
        TELUGU.put("Waiting for your parent to approve.", "మీ కుటుంబ సభ్యుడి అనుమతి కోసం వేచి ఉన్నాం.");
        TELUGU.put("Someone entered your help code. Approve only the person you gave it to.", "ఎవరో మీ సహాయ కోడ్ నమోదు చేశారు. కోడ్ ఇచ్చిన వ్యక్తికే అనుమతి ఇవ్వండి.");
        TELUGU.put("Help session approved. Ends automatically after 20 minutes.", "సహాయానికి అనుమతి ఇచ్చారు. 20 నిమిషాల తర్వాత స్వయంగా ముగుస్తుంది.");
        TELUGU.put("Live screen view is on.", "లైవ్ స్క్రీన్ చూడవచ్చు.");
        TELUGU.put("Unexpected relay message.", "సర్వర్ నుండి అనుకోని సందేశం వచ్చింది.");
        TELUGU.put("Screen sharing stopped.", "స్క్రీన్ షేరింగ్ ఆగింది.");
        TELUGU.put("Help session ended.", "సహాయ సెషన్ ముగిసింది.");
        TELUGU.put("Connection unavailable or lost. Start a fresh session.", "కనెక్షన్ అందుబాటులో లేదు లేదా తెగిపోయింది. కొత్త సెషన్ ప్రారంభించండి.");
        TELUGU.put("No server response.", "సర్వర్ స్పందించలేదు.");
        TELUGU.put("Family service unavailable. Try again.", "కుటుంబ సేవ అందుబాటులో లేదు. మళ్లీ ప్రయత్నించండి.");
        TELUGU.put("Family service unavailable.", "కుటుంబ సేవ అందుబాటులో లేదు.");
        TELUGU.put("V2 relay is not configured yet.", "సర్వర్ ఇంకా సిద్ధంగా లేదు.");
        TELUGU.put("Invalid device registration.", "ఫోన్ నమోదు సరిగా జరగలేదు.");
        TELUGU.put("Family directory is not available.", "కుటుంబ ఫోన్ల జాబితా అందుబాటులో లేదు.");
        TELUGU.put("Family directory busy. Please try again.", "కుటుంబ ఫోన్ల సేవ బిజీగా ఉంది. మళ్లీ ప్రయత్నించండి.");
        TELUGU.put("Invalid device credentials.", "ఫోన్ గుర్తింపు సరైనది కాదు.");
        TELUGU.put("Enter a valid display name.", "సరైన పేరు నమోదు చేయండి.");
        TELUGU.put("POC device limit reached.", "ఫోన్ల గరిష్ఠ పరిమితి చేరుకుంది.");
        TELUGU.put("Remove your paired links before forgetting this device.", "ఈ ఫోన్ తొలగించే ముందు జత చేసిన ఫోన్లను తొలగించండి.");
        TELUGU.put("Only family devices receive requests.", "కుటుంబ ఫోన్లకు మాత్రమే అభ్యర్థనలు వస్తాయి.");
        TELUGU.put("Create the invite on the family member's phone.", "కుటుంబ సభ్యుడి ఫోన్‌లో ఆహ్వానం సృష్టించండి.");
        TELUGU.put("Only a helper can enter an invite.", "సహాయకుడు మాత్రమే ఆహ్వాన కోడ్ నమోదు చేయగలరు.");
        TELUGU.put("Invite expired or already used.", "ఆహ్వానం గడువు ముగిసింది లేదా ఇప్పటికే వాడారు.");
        TELUGU.put("No pairing awaiting your approval.", "మీ అనుమతి కోసం ఇప్పుడు ఏ జత అభ్యర్థనా లేదు.");
        TELUGU.put("Family link limit reached.", "జత చేయగల ఫోన్ల పరిమితి చేరుకుంది.");
        TELUGU.put("Device link not found.", "జత చేసిన ఫోన్ కనిపించలేదు.");
        TELUGU.put("This family member has not paired with you.", "ఈ కుటుంబ సభ్యుడి ఫోన్ మీతో జత కాలేదు.");
        TELUGU.put("Family member has not enabled notifications.", "కుటుంబ సభ్యుడి ఫోన్‌లో నోటిఫికేషన్లు ఆన్ చేయలేదు.");
        TELUGU.put("An approved help session is still active.", "ఇప్పటికే అనుమతించిన సహాయం కొనసాగుతోంది.");
        TELUGU.put("A recent request is still active. Please wait.", "ఇటీవలి అభ్యర్థన ఇంకా కొనసాగుతోంది. వేచి ఉండండి.");
        TELUGU.put("Too many help requests.", "చాలా సహాయ అభ్యర్థనలు పంపారు.");
        TELUGU.put("Notification could not be sent. Ask the family member to reopen ParentHelper.", "నోటిఫికేషన్ పంపలేకపోయాం. కుటుంబ సభ్యుడిని ParentHelper మళ్లీ తెరవమని అడగండి.");
        TELUGU.put("Help request not available.", "సహాయ అభ్యర్థన అందుబాటులో లేదు.");
        TELUGU.put("Only the invited family member can allow help.", "ఆహ్వానించిన కుటుంబ సభ్యుడు మాత్రమే సహాయానికి అనుమతించగలరు.");
        TELUGU.put("Request expired or already answered.", "అభ్యర్థన గడువు ముగిసింది లేదా ఇప్పటికే సమాధానం ఇచ్చారు.");
        TELUGU.put("Finish the pending request before changing language.", "భాష మార్చే ముందు ప్రస్తుత అభ్యర్థనను ముగించండి.");
    }
    private Language(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("app_preferences",Context.MODE_PRIVATE);}
    static boolean selected(Context c){return prefs(c).contains("language");}
    static String code(Context c){return prefs(c).getString("language","en");}
    static void save(Context c,String language){
        if(!"en".equals(language)&&!"te".equals(language))throw new IllegalArgumentException("Unsupported language");
        prefs(c).edit().putString("language",language).apply();
    }
    static String text(Context c,String english,Object... args){
        if(english==null)return "";
        String pattern="te".equals(code(c))?TELUGU.getOrDefault(english,english):english;
        return args.length==0?pattern:String.format(Locale.ROOT,pattern,args);
    }
    static String error(Context c,String english){
        if(!"te".equals(code(c)))return english==null||english.isEmpty()?text(c,"Could not complete the request. Try again."):english;
        return TELUGU.containsKey(english)?text(c,english):text(c,"Could not complete the request. Try again.");
    }
    static AlertDialog choose(Activity activity,Runnable changed){
        return new AlertDialog.Builder(activity).setTitle("Choose your language / మీ భాషను ఎంచుకోండి")
            .setSingleChoiceItems(new String[]{"English","తెలుగు"}, "te".equals(code(activity))?1:0,(dialog,index)->{
                String next=index==1?"te":"en";
                dialog.dismiss();
                if(!next.equals(code(activity))){save(activity,next);changed.run();}
            }).setNegativeButton(text(activity,"Cancel"),null).show();
    }
}

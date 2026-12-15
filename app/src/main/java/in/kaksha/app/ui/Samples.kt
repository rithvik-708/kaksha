package `in`.kaksha.app.ui

import `in`.kaksha.app.data.Lang

/** Built-in sample pages, so the app can be tried without a textbook to hand. */
object Samples {
    data class Sample(val name: String, val lang: Lang, val text: String)

    val all = listOf(
        Sample(
            "Photosynthesis (Class 7 Science)", Lang.EN,
            """Photosynthesis
Photosynthesis is the process by which green plants make their own food. Plants use sunlight, water and carbon dioxide to make glucose and oxygen. This process takes place mainly in the leaves.
The green colour of leaves comes from a pigment called chlorophyll. Chlorophyll captures the energy of sunlight. Tiny pores on the surface of leaves, called stomata, let carbon dioxide enter the leaf and let oxygen leave it.
Water is absorbed by the roots and carried to the leaves through the stem. The glucose made in the leaves is used by the plant for energy and is stored as starch.
Photosynthesis releases oxygen into the air. Almost all living things depend on this oxygen to breathe. Animals that eat plants also get energy from the food made by photosynthesis.
The word equation for photosynthesis is: carbon dioxide + water, in the presence of sunlight and chlorophyll, gives glucose + oxygen."""
        ),
        Sample(
            "प्रकाश संश्लेषण (कक्षा 7 विज्ञान)", Lang.HI,
            """प्रकाश संश्लेषण
प्रकाश संश्लेषण वह प्रक्रिया है जिसके द्वारा हरे पौधे अपना भोजन स्वयं बनाते हैं। पौधे सूर्य के प्रकाश, जल और कार्बन डाइऑक्साइड का उपयोग करके ग्लूकोज और ऑक्सीजन बनाते हैं। यह प्रक्रिया मुख्य रूप से पत्तियों में होती है।
पत्तियों का हरा रंग क्लोरोफिल नामक वर्णक के कारण होता है। क्लोरोफिल सूर्य के प्रकाश की ऊर्जा को ग्रहण करता है। पत्तियों की सतह पर छोटे छिद्र होते हैं जिन्हें रंध्र कहते हैं। रंध्र से कार्बन डाइऑक्साइड पत्ती के अंदर जाती है और ऑक्सीजन बाहर निकलती है।
जड़ें मिट्टी से जल अवशोषित करती हैं और तना इसे पत्तियों तक पहुँचाता है। पत्तियों में बना ग्लूकोज पौधे को ऊर्जा देता है और मंड के रूप में संचित होता है।
प्रकाश संश्लेषण से वायु में ऑक्सीजन मुक्त होती है। लगभग सभी जीव साँस लेने के लिए इसी ऑक्सीजन पर निर्भर हैं।"""
        ),
        Sample(
            "Ohm's Law (Class 10 Physics)", Lang.EN,
            """Ohm's Law
Electric current is the rate of flow of electric charge through a conductor. It is measured in amperes using an ammeter.
Potential difference is the work done to move a unit charge from one point to another. It is measured in volts using a voltmeter.
Ohm's law states that the current through a conductor is directly proportional to the potential difference across its ends, provided the temperature remains constant. In symbols, V = I × R, where R is the resistance of the conductor.
Resistance is the property of a conductor to oppose the flow of current. Its SI unit is the ohm. Resistance depends on the length of the conductor, its area of cross-section and the material it is made of.
A longer wire has more resistance, and a thicker wire has less resistance. Copper and aluminium have low resistance, so they are used to make electric wires."""
        ),
    )
}

/*******************************************************************************
 * Copyright (c) 2026, Oracle and/or its affiliates.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.eclipse.wtp.j2ee.headless.tests.j2ee.headers;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import junit.framework.TestCase;
import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.jst.javaee.application.internal.util.ApplicationResourceFactoryImpl;
import org.eclipse.jst.javaee.application.internal.util.ApplicationResourceImpl;
import org.eclipse.jst.j2ee.internal.common.J2EEVersionUtil;
import org.eclipse.jst.jee.util.internal.JavaEEQuickPeek;

public class Ear11HeaderTest extends TestCase {
    private String xml(String version, String prefix, boolean schema) {
        int number = Integer.parseInt(version);
        String ns = number >= 9 ? "https://jakarta.ee/xml/ns/jakartaee"
                : number >= 7 ? "http://xmlns.jcp.org/xml/ns/javaee" : "http://java.sun.com/xml/ns/javaee";
        return "<" + prefix + "application xmlns" + (prefix.isEmpty() ? "" : ":j") + "=\"" + ns
                + "\" version=\"" + version + "\"" + (schema ? " xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" xsi:schemaLocation=\""
                        + ns + " " + ns + "/application_" + version + ".xsd\"" : "") + ">"
                + "<" + prefix + "module><" + prefix + "web><" + prefix + "web-uri>sample.war</" + prefix + "web-uri>"
                + "<" + prefix + "context-root>/sample</" + prefix + "context-root></" + prefix + "web></" + prefix + "module>"
                + "</" + prefix + "application>";
    }
    public void testEar10And11Headers() {
        for (String version : new String[] {"10", "11"})
            for (String prefix : new String[] {"", "j:"})
                for (boolean schema : new boolean[] {true, false}) {
                    JavaEEQuickPeek peek = new JavaEEQuickPeek(new ByteArrayInputStream(xml(version, prefix, schema).getBytes(StandardCharsets.UTF_8)));
                    assertEquals(JavaEEQuickPeek.APPLICATION_TYPE, peek.getType());
                    assertEquals(Integer.parseInt(version) * 10, peek.getVersion());
                    assertEquals(Integer.parseInt(version) * 10, peek.getJavaEEVersion());
                }
    }
    public void testOlderHeaders() {
        for (String version : new String[] {"5", "6", "7", "8", "9"}) {
            JavaEEQuickPeek peek = new JavaEEQuickPeek(new ByteArrayInputStream(xml(version, "", true).getBytes(StandardCharsets.UTF_8)));
            assertEquals(Integer.parseInt(version) * 10, peek.getVersion());
        }
        JavaEEQuickPeek wrongNamespace = new JavaEEQuickPeek(new ByteArrayInputStream(
                "<application xmlns=\"urn:unrelated\" version=\"11\"/>".getBytes(StandardCharsets.UTF_8)));
        assertEquals(JavaEEQuickPeek.UNKNOWN, wrongNamespace.getVersion());
    }
    public void testChildModuleVersions() {
        for (int platform : new int[] {100, 110}) {
            assertEquals(40, J2EEVersionUtil.convertJ2EEVersionIDToEJBVersionID(platform));
            assertEquals(21, J2EEVersionUtil.convertJ2EEVersionIDToConnectorVersionID(platform));
        }
        assertEquals(61, J2EEVersionUtil.convertJ2EEVersionIDToWebVersionID(110));
        assertEquals(60, J2EEVersionUtil.convertJ2EEVersionIDToWebVersionID(100));
    }
    private ApplicationResourceImpl resource() {
        org.eclipse.jst.javaee.application.internal.metadata.ApplicationPackage.eINSTANCE.eClass();
        ApplicationResourceImpl resource = (ApplicationResourceImpl) new ApplicationResourceFactoryImpl().createResource(URI.createURI("memory:/application.xml"));
        new ResourceSetImpl().getResources().add(resource);
        return resource;
    }
    public void testDescriptorEditRoundTrip() throws Exception {
        for (String version : new String[] {"8", "9", "10", "11"}) {
            ApplicationResourceImpl original = resource();
            ApplicationResourceImpl copy = resource();
            try {
                original.load(new ByteArrayInputStream(xml(version, "", true).getBytes(StandardCharsets.UTF_8)), Collections.emptyMap());
                original.getApplication().getModules().get(0).getWeb().setContextRoot("/edited");
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                original.save(output, Collections.emptyMap());
                copy.load(new ByteArrayInputStream(output.toByteArray()), Collections.emptyMap());
                assertTrue(copy.getErrors().isEmpty());
                assertEquals(version, copy.getApplication().getVersion());
                assertEquals("/edited", copy.getApplication().getModules().get(0).getWeb().getContextRoot());
                assertTrue(output.toString(StandardCharsets.UTF_8.name()).contains("application_" + version + ".xsd"));
            } finally { original.unload(); copy.unload(); }
        }
    }
}

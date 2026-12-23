/*******************************************************************************
 * Copyright (c) 2026, Oracle and/or its affiliates.
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0.
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.eclipse.wtp.j2ee.headless.tests.ear.operations;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipFile;

import javax.xml.parsers.DocumentBuilderFactory;

import junit.framework.TestCase;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.jst.j2ee.application.internal.operations.EARComponentExportDataModelProvider;
import org.eclipse.jst.j2ee.datamodel.properties.IJ2EEComponentExportDataModelProperties;
import org.eclipse.jst.j2ee.earcreation.IEarFacetInstallDataModelProperties;
import org.eclipse.jst.j2ee.project.facet.EARFacetProjectCreationDataModelProvider;
import org.eclipse.jst.j2ee.project.facet.IJ2EEFacetInstallDataModelProperties;
import org.eclipse.wst.common.componentcore.ComponentCore;
import org.eclipse.wst.common.componentcore.datamodel.properties.IFacetInstallDataModelProperties;
import org.eclipse.wst.common.componentcore.datamodel.properties.IFacetProjectCreationDataModelProperties;
import org.eclipse.wst.common.componentcore.datamodel.properties.IFacetProjectCreationDataModelProperties.FacetDataModelMap;
import org.eclipse.wst.common.frameworks.datamodel.DataModelFactory;
import org.eclipse.wst.common.frameworks.datamodel.IDataModel;
import org.eclipse.wst.common.project.facet.core.IFacetedProject;
import org.eclipse.wst.common.project.facet.core.ProjectFacetsManager;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

public class EARSelectedModulesTest extends TestCase {
    private final NullProgressMonitor monitor = new NullProgressMonitor();

    public void testWebModuleInExistingLegacyDescriptor() throws Exception {
        checkSelectedModules("1.4", "2.4", false);
    }

    public void testJavaEE8WebModule() throws Exception {
        checkSelectedModules("8.0", "4.0", false);
    }

    public void testJakartaEE10WebModule() throws Exception {
        checkSelectedModules("10.0", "6.0", false);
    }

    public void testJakartaEE11WebAndEJBModules() throws Exception {
        checkSelectedModules("11.0", "6.1", true);
    }

    private void checkSelectedModules(String earVersion, String webVersion, boolean includeEjb) throws Exception {
        String prefix = "ear-selection-" + UUID.randomUUID();
        IProject ear = project(prefix);
        IProject war = project(prefix + "-web");
        IProject ejb = project(prefix + "-ejb");
        List<IProject> modules = includeEjb ? Arrays.asList(war, ejb) : Collections.singletonList(war);
        IDataModel creation = DataModelFactory.createDataModel(new EARFacetProjectCreationDataModelProvider());
        try {
            installModule(war, "jst.web", webVersion);
            if (includeEjb) {
                installModule(ejb, "jst.ejb", "4.0");
            }
            creation.setStringProperty(IFacetProjectCreationDataModelProperties.FACET_PROJECT_NAME, ear.getName());
            FacetDataModelMap facets = (FacetDataModelMap) creation.getProperty(IFacetProjectCreationDataModelProperties.FACET_DM_MAP);
            IDataModel options = facets.getFacetDataModel("jst.ear");
            options.setProperty(IFacetInstallDataModelProperties.FACET_VERSION, ProjectFacetsManager.getProjectFacet("jst.ear").getVersion(earVersion));
            if ("1.4".equals(earVersion)) {
                options.setStringProperty(IEarFacetInstallDataModelProperties.CONTENT_DIR, "EarContent");
                createLegacyDescriptor(ear);
            }
            options.setProperty(IEarFacetInstallDataModelProperties.J2EE_PROJECTS_LIST, modules);
            options.setBooleanProperty(IJ2EEFacetInstallDataModelProperties.GENERATE_DD, true);
            IStatus status = creation.getDefaultOperation().execute(monitor, null);
            assertTrue(status.toString(), status.isOK());

            IFile descriptor = ComponentCore.createComponent(ear).getRootFolder().getFile("META-INF/application.xml").getUnderlyingFile();
            String descriptorVersion = earVersion.replaceFirst("\\.0$", "");
            try (InputStream in = descriptor.getContents()) {
                checkDescriptor(in, descriptorVersion, war, includeEjb ? ejb : null);
            }
            if (includeEjb) {
                checkExport(ear, descriptorVersion, war, ejb);
            }
        } finally {
            creation.dispose();
            for (IProject owned : Arrays.asList(ear, war, ejb)) {
                if (owned.exists()) {
                    owned.delete(true, true, monitor);
                }
            }
        }
    }

    private void createLegacyDescriptor(IProject ear) throws Exception {
        // The 1.4 loader requires at least one module before it can edit a descriptor.
        ear.create(monitor);
        ear.open(monitor);
        IFolder content = ear.getFolder("EarContent");
        content.create(true, true, monitor);
        IFolder meta = content.getFolder("META-INF");
        meta.create(true, true, monitor);
        String xml = "<application xmlns='http://java.sun.com/xml/ns/j2ee' version='1.4' "
                + "xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance' "
                + "xsi:schemaLocation='http://java.sun.com/xml/ns/j2ee http://java.sun.com/xml/ns/j2ee/application_1_4.xsd'>"
                + "<display-name>Legacy</display-name><module><java>existing-client.jar</java></module></application>";
        meta.getFile("application.xml").create(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), true, monitor);
    }

    private IProject project(String name) {
        return ResourcesPlugin.getWorkspace().getRoot().getProject(name);
    }

    private void installModule(IProject project, String facet, String version) throws Exception {
        project.create(monitor);
        project.open(monitor);
        IFacetedProject faceted = ProjectFacetsManager.create(project, true, monitor);
        faceted.installProjectFacet(ProjectFacetsManager.getProjectFacet("java").getVersion("17"), null, monitor);
        faceted.installProjectFacet(ProjectFacetsManager.getProjectFacet(facet).getVersion(version), null, monitor);
    }

    private void checkDescriptor(InputStream in, String version, IProject war, IProject ejb) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Element app = factory.newDocumentBuilder().parse(in).getDocumentElement();
        assertEquals(version, app.getAttribute("version"));
        String ns = app.getNamespaceURI();
        boolean legacy = "1.4".equals(version);
        if (legacy) {
            assertEquals("existing-client.jar", text(app, ns, "java"));
        }
        assertEquals(legacy || ejb != null ? 2 : 1, app.getElementsByTagNameNS(ns, "module").getLength());
        assertEquals(war.getName() + ".war", text(app, ns, "web-uri"));
        assertEquals(war.getName(), text(app, ns, "context-root").replaceFirst("^/", ""));
        if (ejb != null) {
            assertEquals(ejb.getName() + ".jar", text(app, ns, "ejb"));
        }
    }

    private String text(Element root, String ns, String name) {
        NodeList nodes = root.getElementsByTagNameNS(ns, name);
        assertEquals(name, 1, nodes.getLength());
        return nodes.item(0).getTextContent();
    }

    private void checkExport(IProject ear, String version, IProject war, IProject ejb) throws Exception {
        Path output = Files.createTempFile("selected-modules-", ".ear");
        IDataModel export = DataModelFactory.createDataModel(new EARComponentExportDataModelProvider());
        try {
            export.setStringProperty(IJ2EEComponentExportDataModelProperties.PROJECT_NAME, ear.getName());
            export.setStringProperty(IJ2EEComponentExportDataModelProperties.ARCHIVE_DESTINATION, output.toString());
            export.setBooleanProperty(IJ2EEComponentExportDataModelProperties.OVERWRITE_EXISTING, true);
            IStatus status = export.getDefaultOperation().execute(monitor, null);
            assertTrue(status.toString(), status.isOK());
            try (ZipFile zip = new ZipFile(output.toFile())) {
                assertNotNull(zip.getEntry(war.getName() + ".war"));
                assertNotNull(zip.getEntry(ejb.getName() + ".jar"));
                assertNotNull(zip.getEntry("META-INF/application.xml"));
                try (InputStream in = zip.getInputStream(zip.getEntry("META-INF/application.xml"))) {
                    checkDescriptor(in, version, war, ejb);
                }
            }
        } finally {
            export.dispose();
            Files.deleteIfExists(output);
        }
    }
}
